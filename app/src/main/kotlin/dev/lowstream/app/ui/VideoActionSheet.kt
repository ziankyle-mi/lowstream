package dev.lowstream.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.NavRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoActionSheet(
    video: VideoItem,
    inQueue: Boolean,
    inWatchLater: Boolean,
    isFollowing: Boolean = false,
    onAddToQueue: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onSaveToPlaylist: () -> Unit,
    onNotInterested: () -> Unit,
    onToggleFollow: (ChannelItem) -> Unit = {},
    onOpenChannel: (ChannelItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.ink,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 10.dp)
                    .sizeIn(minWidth = 36.dp, minHeight = 4.dp)
                    .background(colors.rule, RoundedCornerShape(99.dp)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp),
            ) {
                Text(
                    text = video.title,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    letterSpacing = (-0.01).em,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.channelName.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = video.channelName,
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))

            NavRow(
                title = if (inQueue) "Already in Up Next" else "Add to Up Next",
                showChevron = false,
                onClick = {
                    onDismiss()
                    onAddToQueue()
                },
            )
            NavRow(
                title = if (inWatchLater) "Remove from Watch Later" else "Watch Later",
                showChevron = false,
                onClick = {
                    onDismiss()
                    onToggleWatchLater()
                },
            )
            NavRow(
                title = "Save to playlist…",
                showChevron = true,
                onClick = {
                    onDismiss()
                    onSaveToPlaylist()
                },
            )
            NavRow(
                title = "Not interested",
                subtitle = "Hide and show less like this",
                showChevron = false,
                onClick = {
                    onDismiss()
                    onNotInterested()
                },
            )
            if (video.channelUrl.isNotBlank()) {
                val creator = ChannelItem(
                    id = video.channelUrl.hashCode().toUInt().toString(16),
                    url = video.channelUrl,
                    name = video.channelName,
                    avatarUrl = video.channelAvatarUrl,
                )
                NavRow(
                    title = if (isFollowing) "Following ${video.channelName}" else "Follow ${video.channelName}",
                    subtitle = if (isFollowing) "Tap to unfollow" else "See their videos & similar picks in your feed",
                    showChevron = false,
                    onClick = {
                        onDismiss()
                        onToggleFollow(creator)
                    },
                )
                NavRow(
                    title = "Open channel",
                    subtitle = video.channelName.takeIf { it.isNotBlank() },
                    showChevron = true,
                    onClick = {
                        onDismiss()
                        onOpenChannel(creator)
                    },
                )
            }
        }
    }
}
