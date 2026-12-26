package dev.lowstream.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.HeroItem
import dev.lowstream.app.ui.components.HistoryStrip
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

val FeedCategories = listOf("Top", "Podcasts", "Essays", "Coding", "Music", "Gaming", "Tech", "Science", "Film")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    selectedCategory: String,
    videos: List<VideoItem>,
    continueWatching: List<VideoItem>,
    tunedTopics: List<String> = emptyList(),
    isLoading: Boolean,
    error: String?,
    isOnline: Boolean,
    onSelectCategory: (String) -> Unit,
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    onOpenDownloads: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors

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
                                eyebrow = if (tunedTopics.isNotEmpty() && selectedCategory == FeedCategories.first()) {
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
