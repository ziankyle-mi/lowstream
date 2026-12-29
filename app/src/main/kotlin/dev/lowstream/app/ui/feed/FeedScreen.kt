package dev.lowstream.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.uploadGroup
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.HeroItem
import dev.lowstream.app.ui.components.HistoryStrip
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.components.consumeHorizontalScrollEdge
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable
import java.time.LocalDate
import java.time.ZoneId

const val FeedTabTop = "Top"
const val FeedTabFollowing = "Following"

val FeedCategories = listOf(
    FeedTabTop,
    FeedTabFollowing,
    "Podcasts",
    "Essays",
    "Coding",
    "Music",
    "Gaming",
    "Tech",
    "Science",
    "Film",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    selectedCategory: String,
    videos: List<VideoItem>,
    continueWatching: List<VideoItem>,
    followedChannels: List<ChannelItem> = emptyList(),
    tunedTopics: List<String> = emptyList(),
    isLoading: Boolean,
    error: String?,
    isOnline: Boolean,
    onSelectCategory: (String) -> Unit,
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenChannel: (ChannelItem) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onVideoClick: (VideoItem) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    var selectedCreatorUrl by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(followedChannels) {
        if (selectedCreatorUrl != null && followedChannels.none { it.url == selectedCreatorUrl }) {
            selectedCreatorUrl = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        if (!isOnline) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.soft)
                    .clickable(role = Role.Button, onClick = onOpenDownloads),
            ) {
                Text(
                    text = "You're offline · Open downloads",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
                HairlineRule()
            }
        }

        if (selectedCategory == FeedTabFollowing) {
            FollowingFeedBody(
                followedChannels = followedChannels,
                selectedCreatorUrl = selectedCreatorUrl,
                onSelectCreator = { url -> selectedCreatorUrl = if (selectedCreatorUrl == url) null else url },
                videos = videos,
                isLoading = isLoading,
                error = error,
                onSelectCategory = onSelectCategory,
                onOpenChannel = onOpenChannel,
                onOpenSearch = onOpenSearch,
                onVideoClick = onVideoClick,
                onQueue = onQueue,
                onMore = onMore,
                onRetry = onRetry,
            )
            return@Column
        }

        when {
            isLoading && videos.isEmpty() -> {
                ChipRow(
                    items = FeedCategories,
                    selectedItem = selectedCategory,
                    onSelect = onSelectCategory,
                    showDivider = false,
                )
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item(key = "skeleton", contentType = "skeleton") { SkeletonRows(count = 5) }
                }
            }
            error != null && videos.isEmpty() -> {
                ChipRow(
                    items = FeedCategories,
                    selectedItem = selectedCategory,
                    onSelect = onSelectCategory,
                    showDivider = false,
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    EmptyState(
                        title = "Couldn’t load the feed",
                        subtitle = error,
                        actionLabel = "Retry",
                        onAction = onRetry,
                    )
                }
            }
            videos.isEmpty() -> {
                ChipRow(
                    items = FeedCategories,
                    selectedItem = selectedCategory,
                    onSelect = onSelectCategory,
                    showDivider = false,
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    EmptyState(
                        title = "Nothing here yet",
                        subtitle = "Try another topic or search for something specific.",
                        actionLabel = "Refresh",
                        onAction = onRetry,
                    )
                }
            }
            else -> {
                val hero = videos.first()
                val leadRows = remember(videos) { videos.drop(1).take(4) }
                val tailRows = remember(videos) { videos.drop(5) }
                val pullState = rememberPullToRefreshState()
                val listState = rememberLazyListState()
                LaunchedEffect(selectedCategory, hero.id) {
                    listState.scrollToItem(0)
                }
                PullToRefreshBox(
                    isRefreshing = isLoading && videos.isNotEmpty(),
                    onRefresh = onRetry,
                    state = pullState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = isLoading && videos.isNotEmpty(),
                            containerColor = colors.surface,
                            color = colors.ink,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        item(key = "hero_${hero.id}", contentType = "hero") {
                            HeroItem(
                                video = hero,
                                eyebrow = if (tunedTopics.isNotEmpty() && selectedCategory == FeedTabTop) {
                                    "for you · ${tunedTopics.joinToString(" · ")}"
                                } else null,
                                onClick = { onVideoClick(hero) },
                                onQueue = { onQueue(hero) },
                                onMore = { onMore(hero) },
                            )
                        }
                        item(key = "feed_topics", contentType = "chips") {
                            ChipRow(
                                items = FeedCategories,
                                selectedItem = selectedCategory,
                                onSelect = onSelectCategory,
                                showDivider = false,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        items(leadRows, key = { it.id }, contentType = { "video" }) { video ->
                            VideoRow(
                                video = video,
                                showDivider = false,
                                onClick = { onVideoClick(video) },
                                onQueue = { onQueue(video) },
                                onMore = { onMore(video) },
                            )
                        }
                        if (continueWatching.isNotEmpty()) {
                            item(key = "continue", contentType = "continue") {
                                Spacer(Modifier.height(6.dp))
                                HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.5f)
                                SectionLabel("Continue watching")
                                HistoryStrip(items = continueWatching, onClick = onVideoClick)
                                Spacer(Modifier.height(14.dp))
                                HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.5f)
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                        items(tailRows, key = { it.id }, contentType = { "video" }) { video ->
                            VideoRow(
                                video = video,
                                showDivider = false,
                                onClick = { onVideoClick(video) },
                                onQueue = { onQueue(video) },
                                onMore = { onMore(video) },
                            )
                        }
                        item(key = "feed_end_pad", contentType = "spacer") { Spacer(Modifier.height(18.dp)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FollowingFeedBody(
    followedChannels: List<ChannelItem>,
    selectedCreatorUrl: String?,
    onSelectCreator: (String?) -> Unit,
    videos: List<VideoItem>,
    isLoading: Boolean,
    error: String?,
    onSelectCategory: (String) -> Unit,
    onOpenChannel: (ChannelItem) -> Unit,
    onOpenSearch: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val selectedCreator = remember(followedChannels, selectedCreatorUrl) {
        followedChannels.firstOrNull { it.url == selectedCreatorUrl }
    }
    val filteredVideos = remember(videos, selectedCreator) {
        if (selectedCreator == null) videos
        else videos.filter {
            it.channelUrl.equals(selectedCreator.url, ignoreCase = true) ||
                it.channelName.equals(selectedCreator.name, ignoreCase = true)
        }
    }
    val groups = remember(filteredVideos) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        filteredVideos.groupBy { it.uploadGroup(today, zone) }
    }

    ChipRow(
        items = FeedCategories,
        selectedItem = FeedTabFollowing,
        onSelect = onSelectCategory,
        showDivider = false,
    )

    if (followedChannels.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize()) {
            EmptyState(
                title = "No followed creators yet",
                subtitle = "Follow any creator from a video, search, or channel — no account needed.",
                actionLabel = "Find creators",
                onAction = onOpenSearch,
            )
        }
        return
    }

    val pullState = rememberPullToRefreshState()
    val stripScroll = rememberScrollState()
    PullToRefreshBox(
        isRefreshing = isLoading && videos.isNotEmpty(),
        onRefresh = onRetry,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isLoading && videos.isNotEmpty(),
                containerColor = colors.surface,
                color = colors.ink,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = "followed_strip", contentType = "creator_strip") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .consumeHorizontalScrollEdge(stripScroll)
                            .horizontalScroll(stripScroll)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // "All" filter chip avatar
                        val allSelected = selectedCreator == null
                        Column(
                            modifier = Modifier
                                .width(56.dp)
                                .tactileClickable(role = Role.Tab, scale = 0.96f) { onSelectCreator(null) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(if (allSelected) colors.ink else colors.soft)
                                    .border(
                                        width = if (allSelected) 1.5.dp else 0.75.dp,
                                        color = if (allSelected) colors.ink else colors.rule,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${followedChannels.size}",
                                    color = if (allSelected) colors.surface else colors.ink,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "All",
                                color = if (allSelected) colors.ink else colors.muted,
                                fontFamily = InterFontFamily,
                                fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                            )
                        }

                        followedChannels.forEach { ch ->
                            val isSelected = selectedCreator?.url == ch.url
                            Column(
                                modifier = Modifier
                                    .width(60.dp)
                                    .tactileClickable(role = Role.Tab, scale = 0.96f) { onSelectCreator(ch.url) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (isSelected) Modifier.border(2.dp, colors.accent, CircleShape)
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ChannelAvatar(
                                        name = ch.name,
                                        avatarUrl = ch.avatarUrl,
                                        size = if (isSelected) 44.dp else 50.dp,
                                        showNewDot = ch.hasNew && !isSelected,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = ch.name,
                                    color = if (isSelected) colors.ink else colors.muted,
                                    fontFamily = InterFontFamily,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 11.5.sp,
                                    lineHeight = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (selectedCreator != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = selectedCreator.name,
                                color = colors.ink,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .sizeIn(minHeight = 40.dp)
                                    .tactileClickable(role = Role.Button, scale = 0.97f) {
                                        onOpenChannel(selectedCreator)
                                    },
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Text(
                                    text = "Open channel",
                                    color = colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.drawBehind {
                                        val y = size.height + 3.dp.toPx()
                                        drawLine(colors.ink, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                                    },
                                )
                            }
                        }
                    }
                    HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.55f)
                }
            }

            when {
                isLoading && videos.isEmpty() -> {
                    item(key = "following_skeleton", contentType = "skeleton") { SkeletonRows(count = 5) }
                }
                error != null && videos.isEmpty() -> {
                    item(key = "following_error", contentType = "empty") {
                        EmptyState(
                            title = "Couldn’t load uploads",
                            subtitle = error,
                            actionLabel = "Retry",
                            onAction = onRetry,
                        )
                    }
                }
                filteredVideos.isEmpty() -> {
                    item(key = "following_empty", contentType = "empty") {
                        EmptyState(
                            title = if (selectedCreator != null) "No recent uploads from ${selectedCreator.name}" else "No recent uploads",
                            subtitle = "Pull to refresh or open their channel to browse older videos.",
                            actionLabel = if (selectedCreator != null) "Open channel" else "Refresh",
                            onAction = {
                                if (selectedCreator != null) onOpenChannel(selectedCreator) else onRetry()
                            },
                        )
                    }
                }
                else -> {
                    groups.forEach { (label, group) ->
                        item(key = "following_group_$label", contentType = "label") {
                            SectionLabel(label, uppercase = false)
                        }
                        items(group, key = { "fol_${it.id}" }, contentType = { "video" }) { v ->
                            VideoRow(
                                video = v,
                                showDivider = false,
                                onClick = { onVideoClick(v) },
                                onQueue = { onQueue(v) },
                                onMore = { onMore(v) },
                            )
                        }
                    }
                    item(key = "following_end_pad", contentType = "spacer") { Spacer(Modifier.height(18.dp)) }
                }
            }
        }
    }
}
