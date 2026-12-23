package dev.lowstream.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

val GrayscaleFilter: ColorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun DurationBadge(
    durationSec: Long,
    modifier: Modifier = Modifier,
) {
    if (durationSec <= 0L) return
    val colors = LowstreamThemeTokens.colors
    Text(
        text = Formatters.duration(durationSec),
        color = colors.badgeInk,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 12.sp,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(colors.badgeScrim)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun HeroItem(
    video: VideoItem,
    onClick: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onQueue, onLongClickLabel = "Add to queue"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.soft),
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                DurationBadge(
                    durationSec = video.durationSec,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = video.title,
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                letterSpacing = (-0.02).em,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = buildMetaLine(video),
                color = colors.muted,
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
            )
        }
        HairlineRule()
    }
}

@Composable
fun VideoRow(
    video: VideoItem,
    onClick: () -> Unit,
    subtitleOverride: String? = null,
    showDivider: Boolean = true,
    enabled: Boolean = true,
    onQueue: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    Column(
        modifier = modifier.fillMaxWidth().combinedClickable(
            enabled = enabled, role = Role.Button, onClick = onClick, onLongClick = onQueue,
            onLongClickLabel = if (onQueue != null) "Add to queue" else null,
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 370.dp || LocalDensity.current.fontScale > 1.3f
            val thumbWidth = if (compact || trailing != null) (maxWidth * .29f).coerceAtMost(120.dp) else 150.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 16.dp else 22.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.soft),
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    DurationBadge(
                        durationSec = video.durationSec,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = subtitleOverride ?: buildCompactMetaLine(video),
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                    )
                }
                if (trailing != null) {
                    trailing()
                }
            }
        }
        if (showDivider) {
            HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
        }
    }
}

@Composable
fun ChannelAvatar(
    name: String,
    avatarUrl: String,
    size: Dp = 44.dp,
    grayscale: Boolean = true,
    showNewDot: Boolean = false,
) {
    val colors = LowstreamThemeTokens.colors
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(colors.ink),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (grayscale) GrayscaleFilter else null,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = Formatters.initials(name),
                    color = colors.surface,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (showNewDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.ink),
            )
        }
    }
}

@Composable
fun HistoryStrip(
    items: List<VideoItem>,
    onClick: (VideoItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { video ->
            Column(
                modifier = Modifier
                    .width(150.dp)
                    .clickable(role = Role.Button) { onClick(video) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.soft),
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    DurationBadge(
                        durationSec = video.durationSec,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(colors.rule),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.watchedProgress.coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(colors.ink),
                    )
                }
            }
        }
    }
}

@Composable
fun StorageBar(
    offlineBytes: Long,
    freeBytes: Long,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    val ratio = if (freeBytes + offlineBytes > 0L) {
        (offlineBytes.toFloat() / (freeBytes + offlineBytes).toFloat()).coerceIn(0.02f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.rule),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (offlineBytes > 0L) ratio else 0f)
                    .fillMaxHeight()
                    .background(colors.ink),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${Formatters.bytes(offlineBytes).uppercase()} OFFLINE · ${Formatters.bytes(freeBytes).uppercase()} FREE",
            color = colors.muted,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            letterSpacing = 0.04.em,
        )
    }
}

@Composable
fun MiniPlayer(
    video: VideoItem,
    isPlaying: Boolean,
    progress: Float,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    var dragX by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(dragX) > 72.dp.toPx()) onClose()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                    onHorizontalDrag = { _, delta -> dragX += delta },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(colors.rule),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(colors.ink),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(start = 22.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.soft),
            )
            Text(
                text = video.title,
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(role = Role.Button, onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                LowIcon(
                    kind = if (isPlaying) IconKind.PAUSE else IconKind.PLAY,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    size = 20.dp,
                )
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                LowIcon(IconKind.CLOSE, contentDescription = "Close mini player", size = 20.dp)
            }
        }
    }
}

@Composable
fun LowstreamSeekBar(
    positionMs: Long,
    durationMs: Long,
    chapters: List<Chapter> = emptyList(),
    onSeek: (Long) -> Unit,
    showInlineTime: Boolean = true,
    modifier: Modifier = Modifier,
    onDrag: (Boolean) -> Unit = {},
) {
    val colors = LowstreamThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastChapterHit by remember { mutableStateOf(-1) }

    val safeDur = durationMs.coerceAtLeast(1L)
    val fraction = if (isDragging) dragFraction else (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (isDragging) (dragFraction * safeDur).toLong() else positionMs

    val trackMod = Modifier
        .height(48.dp)
        .semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            if (durationMs > 0) setProgress { value ->
                onSeek((value.coerceIn(0f, 1f) * safeDur).toLong())
                true
            }
            contentDescription = "Playback position ${Formatters.spokenDurationMs(displayPosMs)} of ${Formatters.spokenDurationMs(durationMs)}"
        }
        .onKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
            val delta = when (it.key) {
                Key.DirectionLeft -> -10_000L
                Key.DirectionRight -> 10_000L
                else -> return@onKeyEvent false
            }
            onSeek((positionMs + delta).coerceIn(0L, safeDur))
            true
        }
        .focusable(enabled = durationMs > 0)
        .pointerInput(safeDur, chapters) {
            detectTapGestures { offset ->
                val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                onSeek((f * safeDur).toLong())
            }
        }
        .pointerInput(safeDur, chapters) {
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    isDragging = true
                    onDrag(true)
                    dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                },
                onDragEnd = {
                    onSeek((dragFraction * safeDur).toLong())
                    isDragging = false
                    onDrag(false)
                    lastChapterHit = -1
                },
                onDragCancel = {
                    isDragging = false
                    onDrag(false)
                    lastChapterHit = -1
                },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val f = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    dragFraction = f
                    val posMs = (f * safeDur).toLong()
                    val idx = chapters.indexOfLast { it.startMs <= posMs }
                    if (idx != -1 && idx != lastChapterHit) {
                        lastChapterHit = idx
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
            )
        }

    if (showInlineTime && LocalDensity.current.fontScale <= 1.4f) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SeekCanvas(fraction = fraction, ruleColor = colors.muted, inkColor = colors.ink, modifier = Modifier.weight(1f).then(trackMod))
            Text(
                text = "${Formatters.durationMs(displayPosMs)} / ${Formatters.durationMs(durationMs)}",
                color = colors.ink,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 13.sp,
            )
        }
    } else {
        Column(modifier = modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            SeekCanvas(fraction = fraction, ruleColor = colors.muted, inkColor = colors.ink, modifier = Modifier.fillMaxWidth().then(trackMod))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Formatters.durationMs(displayPosMs), color = colors.muted, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                Text(Formatters.durationMs(durationMs), color = colors.muted, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SeekCanvas(
    fraction: Float,
    ruleColor: androidx.compose.ui.graphics.Color,
    inkColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
) {
    Canvas(modifier = modifier) {
        val cy = size.height / 2f
        val trackH = 2.dp.toPx()
        val thumbR = 5.dp.toPx()
        val x = (size.width * fraction).coerceIn(0f, size.width)
        drawLine(ruleColor, Offset(0f, cy), Offset(size.width, cy), strokeWidth = trackH)
        drawLine(inkColor, Offset(0f, cy), Offset(x, cy), strokeWidth = trackH)
        drawCircle(inkColor, radius = thumbR, center = Offset(x, cy))
    }
}

private fun buildMetaLine(v: VideoItem): String {
    val parts = buildList {
        if (v.channelName.isNotBlank()) add(v.channelName)
        if (v.viewCount >= 0L) add(Formatters.views(v.viewCount))
        if (v.uploadedText.isNotBlank()) add(v.uploadedText)
    }
    return parts.joinToString(" · ")
}

private fun buildCompactMetaLine(v: VideoItem): String {
    val parts = buildList {
        if (v.channelName.isNotBlank()) add(v.channelName)
        if (v.uploadedText.isNotBlank()) add(v.uploadedText)
        else if (v.durationSec > 0L) add(Formatters.duration(v.durationSec))
    }
    return parts.joinToString(" · ")
}
