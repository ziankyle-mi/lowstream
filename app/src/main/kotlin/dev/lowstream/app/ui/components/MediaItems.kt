package dev.lowstream.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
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
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.pressScaleFor
import dev.lowstream.app.ui.theme.tactileClickable
import kotlinx.coroutines.launch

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
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.badgeScrim)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun HeroItem(
    video: VideoItem,
    eyebrow: String? = null,
    onClick: () -> Unit,
    onQueue: () -> Unit,
    onMore: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    val source = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScaleFor(source, scale = 0.992f)
            .combinedClickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onQueue,
                onLongClickLabel = "Add to queue",
            ),
    ) {
        // Full-bleed edge-to-edge 16:9 frame matching the quiet cinema mockup
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(colors.soft),
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = if (onMore != null) 6.dp else 20.dp, top = 16.dp, bottom = 18.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    letterSpacing = (-0.03).em,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                val monoMeta = buildList {
                    if (video.durationSec > 0L) add(Formatters.duration(video.durationSec))
                    if (video.channelName.isNotBlank()) add(video.channelName)
                }.joinToString(" · ")
                if (monoMeta.isNotBlank()) {
                    Text(
                        text = monoMeta,
                        color = colors.muted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!eyebrow.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = eyebrow,
                        color = colors.muted.copy(alpha = 0.78f),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onMore != null) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onMore),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(
                        kind = IconKind.MORE_VERT,
                        contentDescription = "More options for ${video.title}",
                        size = 18.dp,
                        tint = colors.muted.copy(alpha = 0.72f),
                    )
                }
            }
        }
        HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.55f)
    }
}

@Composable
fun VideoRow(
    video: VideoItem,
    onClick: () -> Unit,
    subtitleOverride: String? = null,
    showDivider: Boolean = false,
    enabled: Boolean = true,
    onQueue: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    val source = remember { MutableInteractionSource() }
    val hasRightAction = trailing != null || onMore != null
    Column(
        modifier = modifier.fillMaxWidth()
            .pressScaleFor(source, enabled, 0.988f)
            .combinedClickable(
                interactionSource = source,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onQueue,
                onLongClickLabel = if (onQueue != null) "Add to queue" else null,
            ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 370.dp || LocalDensity.current.fontScale > 1.3f
            val thumbWidth = if (compact || trailing != null) (maxWidth * .29f).coerceAtMost(116.dp) else 132.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (compact) 16.dp else 20.dp,
                        end = if (hasRightAction) 6.dp else if (compact) 16.dp else 20.dp,
                        top = 10.dp,
                        bottom = 10.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.soft),
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        letterSpacing = (-0.01).em,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitleOverride ?: buildCompactMetaLine(video),
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (trailing != null) {
                    trailing()
                } else if (onMore != null) {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .tactileClickable(role = Role.Button, onClick = onMore),
                        contentAlignment = Alignment.Center,
                    ) {
                        LowIcon(
                            kind = IconKind.MORE_VERT,
                            contentDescription = "More options for ${video.title}",
                            size = 18.dp,
                            tint = colors.muted.copy(alpha = 0.65f),
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.45f)
        }
    }
}

@Composable
fun ChannelAvatar(
    name: String,
    avatarUrl: String,
    size: Dp = 44.dp,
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
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = Formatters.initials(name),
                    color = colors.surface,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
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
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .consumeHorizontalScrollEdge(scrollState)
            .horizontalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items.forEach { video ->
            Column(
                modifier = Modifier
                    .width(176.dp)
                    .tactileClickable(scale = 0.98f, role = Role.Button) { onClick(video) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.soft),
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(video.watchedProgress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(colors.accent),
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    text = video.title,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
            text = "${Formatters.bytes(offlineBytes)} offline · ${Formatters.bytes(freeBytes)} free",
            color = colors.muted,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            letterSpacing = 0.em,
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
    val scope = rememberCoroutineScope()
    val dragX = remember { Animatable(0f) }
    val dismissPx = with(LocalDensity.current) { 72.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = dragX.value
                    alpha = 1f - (kotlin.math.abs(dragX.value) / (dismissPx * 2.5f)).coerceIn(0f, 0.55f)
                }
                .clip(RoundedCornerShape(14.dp))
                .background(colors.soft)
                .border(0.75.dp, colors.rule, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (kotlin.math.abs(dragX.value) > dismissPx) onClose()
                            scope.launch { dragX.animateTo(0f, tween(180, easing = LowEase)) }
                        },
                        onDragCancel = { scope.launch { dragX.animateTo(0f, tween(180, easing = LowEase)) } },
                        onHorizontalDrag = { _, delta ->
                            scope.launch { dragX.snapTo((dragX.value + delta).coerceIn(-dismissPx * 2f, dismissPx * 2f)) }
                        },
                    )
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onOpen)
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (video.channelName.isNotBlank()) {
                        Text(
                            text = video.channelName,
                            color = colors.muted,
                            fontFamily = InterFontFamily,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onTogglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(
                        kind = if (isPlaying) IconKind.PAUSE else IconKind.PLAY,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        size = 19.dp,
                    )
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.CLOSE, contentDescription = "Close mini player", size = 18.dp, tint = colors.muted)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.rule.copy(alpha = 0.5f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(colors.ink),
                )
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
    inkColor: androidx.compose.ui.graphics.Color? = null,
    ruleColor: androidx.compose.ui.graphics.Color? = null,
    modifier: Modifier = Modifier,
    onDrag: (Boolean) -> Unit = {},
) {
    val colors = LowstreamThemeTokens.colors
    val ink = inkColor ?: colors.ink
    val rule = ruleColor ?: colors.muted
    val haptics = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastChapterHit by remember { mutableStateOf(-1) }

    val safeDur = durationMs.coerceAtLeast(1L)
    val fraction = if (isDragging) dragFraction else (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (isDragging) (dragFraction * safeDur).toLong() else positionMs
    val thumbScale by animateFloatAsState(if (isDragging) 1.35f else 1f, tween(140, easing = LowEase), label = "seekThumb")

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

    val chapterFractions = remember(chapters, safeDur) {
        if (durationMs <= 0L) emptyList()
        else chapters.mapNotNull { ch ->
            val f = ch.startMs.toFloat() / safeDur.toFloat()
            if (f in 0.02f..0.98f) f else null
        }
    }

    if (showInlineTime && LocalDensity.current.fontScale <= 1.4f) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SeekCanvas(
                fraction = fraction,
                chapterFractions = chapterFractions,
                ruleColor = rule,
                inkColor = ink,
                thumbScale = thumbScale,
                modifier = Modifier.weight(1f).then(trackMod),
            )
            Text(
                text = "${Formatters.durationMs(displayPosMs)} / ${Formatters.durationMs(durationMs)}",
                color = ink,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 13.sp,
            )
        }
    } else {
        Column(modifier = modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            SeekCanvas(
                fraction = fraction,
                chapterFractions = chapterFractions,
                ruleColor = rule,
                inkColor = ink,
                thumbScale = thumbScale,
                modifier = Modifier.fillMaxWidth().then(trackMod),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Formatters.durationMs(displayPosMs), color = rule, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                Text(Formatters.durationMs(durationMs), color = rule, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SeekCanvas(
    fraction: Float,
    chapterFractions: List<Float>,
    ruleColor: androidx.compose.ui.graphics.Color,
    inkColor: androidx.compose.ui.graphics.Color,
    thumbScale: Float,
    modifier: Modifier,
) {
    val surfaceColor = LowstreamThemeTokens.colors.surface
    Canvas(modifier = modifier) {
        val cy = size.height / 2f
        val trackH = 2.dp.toPx()
        val thumbR = 5.dp.toPx() * thumbScale
        val x = (size.width * fraction).coerceIn(0f, size.width)
        drawLine(ruleColor, Offset(0f, cy), Offset(size.width, cy), strokeWidth = trackH)
        drawLine(inkColor, Offset(0f, cy), Offset(x, cy), strokeWidth = trackH)
        // Chapter notches on track so tactile chapter haptics have a visible signifier
        val notchH = 4.dp.toPx()
        val notchW = 1.5.dp.toPx()
        chapterFractions.forEach { cf ->
            val cx = size.width * cf
            drawLine(surfaceColor, Offset(cx, cy - notchH), Offset(cx, cy + notchH), strokeWidth = notchW)
        }
        drawCircle(inkColor, radius = thumbR, center = Offset(x, cy))
    }
}

private fun buildCompactMetaLine(v: VideoItem): String {
    val parts = buildList {
        if (v.channelName.isNotBlank()) add(v.channelName)
        if (v.durationSec > 0L) add(Formatters.duration(v.durationSec))
        else if (v.uploadedText.isNotBlank()) add(v.uploadedText)
    }
    return parts.joinToString(" · ")
}
