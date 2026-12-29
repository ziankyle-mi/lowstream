package dev.lowstream.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.SearchFilter
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.BrowseState
import dev.lowstream.app.ui.MoreResults
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable

private val QuickTopics = listOf("Podcasts", "Coding", "Video essays", "Science", "Music", "Film")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    filter: SearchFilter,
    state: BrowseState,
    followedUrls: Set<String> = emptySet(),
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    hasSearched: Boolean,
    onQueryChange: (String) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onSubmitSearch: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (ChannelItem) -> Unit,
    onToggleFollow: (ChannelItem) -> Unit = {},
) {
    val colors = LowstreamThemeTokens.colors
    val videos = state.results.videos
    val channels = state.results.channels
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        // Quiet bottom-rule editorial search field (no pill or border box)
        Column(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LowIcon(IconKind.SEARCH, contentDescription = null, size = 18.dp, tint = colors.muted)
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f).sizeIn(minHeight = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search videos or channels",
                            color = colors.muted,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.ink,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                        ),
                        cursorBrush = SolidColor(colors.ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                onSubmitSearch()
                            },
                        ),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Search videos or channels" },
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable(role = Role.Button) {
                                onQueryChange("")
                                focus.requestFocus()
                                keyboard?.show()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LowIcon(IconKind.CLOSE, contentDescription = "Clear search", size = 18.dp, tint = colors.muted)
                    }
                }
            }
            HairlineRule(alpha = 0.85f)
        }

        ChipRow(
            items = SearchFilter.entries.map { it.label },
            selectedItem = filter.label,
            onSelect = { label ->
                SearchFilter.entries.firstOrNull { it.label == label }?.let(onFilterChange)
            },
            showDivider = false,
        )

        when {
            state.loading && state.results.next == null -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item { SkeletonRows(count = 5) }
                }
            }
            state.failed && state.results.next == null -> {
                EmptyState(
                    title = "Search failed",
                    subtitle = "Check your connection and try again.",
                    actionLabel = "Retry",
                    onAction = onSubmitSearch,
                )
            }
            !hasSearched -> {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp)) {
                    Text(
                        text = "Search without an account",
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Try a topic or type any video or channel name above.",
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        QuickTopics.forEach { topic ->
                            Box(
                                modifier = Modifier
                                    .sizeIn(minHeight = 48.dp)
                                    .tactileClickable(role = Role.Button, scale = 0.97f) {
                                        keyboard?.hide()
                                        onQueryChange(topic)
                                        onSubmitSearch()
                                    },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = topic,
                                    color = colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp,
                                )
                            }
                        }
                    }
                }
            }
            filter == SearchFilter.CHANNELS -> {
                if (channels.isEmpty() && state.results.next == null) {
                    EmptyState("No channels found", "Try a different name or switch to Videos.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(channels, key = { it.url }, contentType = { "channel" }) { ch ->
                            ChannelRow(
                                channel = ch,
                                isFollowing = ch.url in followedUrls,
                                onToggleFollow = { onToggleFollow(ch) },
                                onClick = {
                                    keyboard?.hide()
                                    onChannelClick(ch)
                                },
                            )
                        }
                        item(key = "more_channels", contentType = "more") { MoreResults(state) }
                    }
                }
            }
            videos.isEmpty() && state.results.next == null -> {
                EmptyState("No videos found", "Try broader keywords or turn off Long-form.")
            }
            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.id }, contentType = { "video" }) { v ->
                        VideoRow(
                            video = v,
                            showDivider = false,
                            onQueue = { onQueue(v) },
                            onMore = { onMore(v) },
                            subtitleOverride = listOfNotNull(
                                v.channelName.takeIf { it.isNotBlank() },
                                v.durationSec.takeIf { it > 0L }?.let(Formatters::duration),
                                v.viewCount.takeIf { it >= 0L }?.let(Formatters::views),
                            ).joinToString(" · "),
                            onClick = {
                                keyboard?.hide()
                                onVideoClick(v)
                            },
                        )
                    }
                    item(key = "more_videos", contentType = "more") { MoreResults(state) }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: ChannelItem,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ChannelAvatar(name = channel.name, avatarUrl = channel.avatarUrl, size = 50.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                val meta = listOfNotNull(
                    channel.subscriberCount.takeIf { it >= 0L }?.let { "${Formatters.countShort(it)} subscribers" },
                    channel.videoCount.takeIf { it >= 0L }?.let { "${Formatters.countShort(it)} videos" },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, color = colors.muted, fontFamily = InterFontFamily, fontSize = 13.sp)
                }
            }
            Box(
                modifier = Modifier
                    .sizeIn(minHeight = 48.dp)
                    .tactileClickable(role = Role.Button, scale = 0.96f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFollow()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isFollowing) "Following" else "Follow",
                    color = if (isFollowing) colors.muted else colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = if (isFollowing) FontWeight.Normal else FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .drawBehind {
                            if (!isFollowing) {
                                val y = size.height + 4.dp.toPx()
                                drawLine(colors.ink, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                            }
                        },
                )
            }
        }
        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
    }
}
