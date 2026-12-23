package dev.lowstream.app.ui.subs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.TopBarIconButton
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun SubscriptionsScreen(
    channels: List<ChannelItem>,
    videos: List<VideoItem>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onChannelClick: (ChannelItem) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val dayMs = 86_400_000L
    val now = System.currentTimeMillis()
    val today = videos.filter {
        (it.uploadedTimestamp > 0L && now - it.uploadedTimestamp <= dayMs) ||
            it.uploadedText.contains("hour", ignoreCase = true) ||
            it.uploadedText.contains("minute", ignoreCase = true)
    }
    val thisWeek = videos - today.toSet()

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(
            title = "Subscriptions",
            isSubScreen = true,
            onBack = onBack,
            actions = {
                TopBarIconButton(IconKind.FILTER, contentDescription = "Refresh subscriptions", onClick = onRefresh)
            },
        )

        if (channels.isEmpty()) {
            EmptyState(
                title = "No subscriptions yet",
                subtitle = "Open any channel and tap Subscribe. Stored locally on your device.",
            )
            return@Column
        }

        // Channel avatar strip matching reference 02 panel 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            channels.forEach { ch ->
                Column(
                    modifier = Modifier
                        .width(62.dp)
                        .clickable(role = Role.Button) { onChannelClick(ch) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ChannelAvatar(
                        name = ch.name,
                        avatarUrl = ch.avatarUrl,
                        size = 54.dp,
                        showNewDot = ch.hasNew,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = ch.name,
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        HairlineRule()

        when {
            isLoading && videos.isEmpty() -> LazyColumn { item { SkeletonRows(4) } }
            videos.isEmpty() -> EmptyState("Quiet feed", "Pull refresh to fetch latest uploads from your channels.", "Refresh", onRefresh)
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (today.isNotEmpty()) {
                    item { SectionLabel("Today", uppercase = false) }
                    items(today, key = { "t_${it.id}" }) { v ->
                        VideoRow(video = v, onClick = { onVideoClick(v) })
                    }
                }
                if (thisWeek.isNotEmpty()) {
                    item { SectionLabel("This Week", uppercase = false) }
                    items(thisWeek, key = { "w_${it.id}" }) { v ->
                        VideoRow(video = v, onClick = { onVideoClick(v) })
                    }
                }
            }
        }
    }
}
