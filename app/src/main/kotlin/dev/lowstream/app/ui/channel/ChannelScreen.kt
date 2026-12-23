package dev.lowstream.app.ui.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.PlaylistSummary
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.TopBarIconButton
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun ChannelScreen(
    channel: ChannelItem,
    videos: List<VideoItem>,
    playlists: List<PlaylistSummary>,
    isSubscribed: Boolean,
    isLoading: Boolean,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Videos", "Playlists", "About")

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(
            title = "",
            isSubScreen = true,
            onBack = onBack,
            actions = {
                TopBarIconButton(IconKind.SEARCH, contentDescription = "Search", onClick = onSearchClick)
            },
        )

        // Header matching reference 02 panel 3
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ChannelAvatar(name = channel.name, avatarUrl = channel.avatarUrl, size = 56.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
                val meta = listOfNotNull(
                    channel.subscriberCount.takeIf { it >= 0L }?.let {
                        val suffix = if (it == 1L) "subscriber" else "subscribers"
                        "${Formatters.countShort(it)} $suffix"
                    },
                    channel.videoCount.takeIf { it >= 0L }?.let { "${Formatters.countShort(it)} videos" },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(meta, color = colors.muted, fontFamily = InterFontFamily, fontSize = 13.sp)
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

        // Underline tab bar
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            tabs.forEachIndexed { idx, label ->
                val active = idx == selectedTab
                Column(
                    modifier = Modifier
                        .sizeIn(minHeight = 48.dp)
                        .clickable(role = Role.Tab) { selectedTab = idx },
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        text = label,
                        color = if (active) colors.ink else colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(2.dp)
                            .background(if (active) colors.ink else colors.surface),
                    )
                }
            }
        }
        HairlineRule()

        when {
            isLoading && videos.isEmpty() -> LazyColumn { item { SkeletonRows(4) } }
            selectedTab == 0 -> {
                if (videos.isEmpty()) EmptyState("No videos", "This channel has no public videos available.")
                else LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.id }) { v -> VideoRow(video = v, onClick = { onVideoClick(v) }) }
                }
            }
            selectedTab == 1 -> {
                if (playlists.isEmpty()) EmptyState("No playlists", "No public playlists found for this channel.")
                else LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(playlists, key = { it.url }) { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = p.thumbnailUrl,
                                contentDescription = p.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.width(120.dp).aspectRatio(16f / 10f).clip(RoundedCornerShape(6.dp)).background(colors.soft),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, color = colors.ink, fontFamily = InterFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("${p.streamCount} videos", color = colors.muted, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                            }
                        }
                        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
                    }
                }
            }
            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Column(modifier = Modifier.padding(22.dp)) {
                            Text(
                                text = channel.description.ifBlank { "No channel description." },
                                color = colors.ink,
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
