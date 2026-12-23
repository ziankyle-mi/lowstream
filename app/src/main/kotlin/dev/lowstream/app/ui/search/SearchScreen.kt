package dev.lowstream.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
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

@Composable
fun SearchScreen(
    query: String,
    filter: SearchFilter,
    state: BrowseState,
    onQueue: (VideoItem) -> Unit,
    hasSearched: Boolean,
    onQueryChange: (String) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onSubmitSearch: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (ChannelItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val videos = state.results.videos
    val channels = state.results.channels
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        // Search input matching reference 02 panel 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.soft)
                .border(1.dp, colors.rule, RoundedCornerShape(8.dp))
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LowIcon(IconKind.SEARCH, contentDescription = null, size = 18.dp, tint = colors.muted)
            Spacer(Modifier.width(10.dp))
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

        ChipRow(
            items = SearchFilter.entries.map { it.label },
            selectedItem = filter.label,
            onSelect = { label ->
                SearchFilter.entries.firstOrNull { it.label == label }?.let(onFilterChange)
            },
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
            !hasSearched -> Unit
            filter == SearchFilter.CHANNELS -> {
                if (channels.isEmpty() && state.results.next == null) {
                    EmptyState("No channels found", "Try a different name or switch to Videos.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(channels, key = { it.url }) { ch ->
                            ChannelRow(channel = ch, onClick = { onChannelClick(ch) })
                        }
                        item { MoreResults(state) }
                    }
                }
            }
            videos.isEmpty() && state.results.next == null -> {
                EmptyState("No videos found", "Try broader keywords or turn off Long-form.")
            }
            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.id }) { v ->
                        VideoRow(
                            video = v,
                            onQueue = { onQueue(v) },
                            subtitleOverride = listOfNotNull(
                                v.channelName.takeIf { it.isNotBlank() },
                                listOfNotNull(
                                    v.viewCount.takeIf { it >= 0L }?.let(Formatters::views),
                                    v.uploadedText.takeIf { it.isNotBlank() },
                                ).joinToString(" · ").takeIf { it.isNotBlank() },
                            ).joinToString("\n"),
                            onClick = { onVideoClick(v) },
                        )
                    }
                    item { MoreResults(state) }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(channel: ChannelItem, onClick: () -> Unit) {
    val colors = LowstreamThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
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
                    fontWeight = FontWeight.Medium,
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
        }
        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
    }
}
