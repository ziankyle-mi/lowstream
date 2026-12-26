package dev.lowstream.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.queueSecondsLeft
import dev.lowstream.app.playback.PlaybackProgress
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable

@Composable
fun UpNextScreen(
    playback: PlaybackUiState,
    progress: PlaybackProgress,
    onClose: () -> Unit,
    onPlayItem: (VideoItem) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (String) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val queue = playback.queue
    val seconds = queueSecondsLeft(queue, playback.activeVideo?.id, progress.positionMs)

    Column(modifier = Modifier.fillMaxSize().background(colors.surface).navigationBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.sizeIn(48.dp, 48.dp).tactileClickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                LowIcon(IconKind.CHEVRON_DOWN, contentDescription = "Close queue", size = 22.dp)
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Up Next",
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.02).em,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier.sizeIn(48.dp, 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                LowIcon(IconKind.QUEUE, contentDescription = null, size = 20.dp, tint = colors.muted)
            }
        }
        HairlineRule()

        if (queue.isEmpty()) {
            EmptyState("Queue is empty", "Hold a video to add it here.")
            return@Column
        }

        Text(
            text = "${queue.size} ${if (queue.size == 1) "video" else "videos"} · ${Formatters.remainingTime(seconds)}",
            color = colors.muted,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            letterSpacing = 0.em,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
        )
        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))

        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(queue, key = { _, v -> v.id }, contentType = { _, _ -> "queue_item" }) { idx, video ->
                val isCurrent = video.id == playback.activeVideo?.id
                val sub = if (isCurrent) {
                    "${video.channelName}\nNOW PLAYING · ${Formatters.durationMs(progress.positionMs)} / ${Formatters.durationMs(progress.durationMs)}"
                } else {
                    "${video.channelName} · ${Formatters.duration(video.durationSec)}"
                }
                VideoRow(
                    video = video,
                    subtitleOverride = sub,
                    modifier = Modifier.semantics {
                        customActions = buildList {
                            if (idx > 0) add(CustomAccessibilityAction("Move up") { onMoveUp(idx); true })
                            if (idx < queue.lastIndex) add(CustomAccessibilityAction("Move down") { onMoveDown(idx); true })
                        }
                    },
                    onClick = { onPlayItem(video) },
                    trailing = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (idx > 0) MoveButton(up = true) { onMoveUp(idx) }
                            if (idx < queue.lastIndex) MoveButton(up = false) { onMoveDown(idx) }
                            if (!isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .tactileClickable(role = Role.Button) { onRemove(video.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LowIcon(IconKind.CLOSE, contentDescription = "Remove from queue", size = 16.dp, tint = colors.muted)
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun MoveButton(up: Boolean, move: () -> Unit) {
    Box(Modifier.sizeIn(48.dp, 48.dp).tactileClickable(role = Role.Button, onClick = move),
        contentAlignment = Alignment.Center) {
        LowIcon(IconKind.CHEVRON_DOWN, if (up) "Move up" else "Move down",
            modifier = Modifier.rotate(if (up) 180f else 0f), size = 18.dp)
    }
}
