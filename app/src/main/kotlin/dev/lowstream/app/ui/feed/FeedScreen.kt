package dev.lowstream.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.HeroItem
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.TopBarIconButton
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

val FeedCategories = listOf("All", "Subscriptions", "Architecture", "Design", "Essays", "Audio")

@Composable
fun FeedScreen(
    selectedCategory: String,
    videos: List<VideoItem>,
    isLoading: Boolean,
    error: String?,
    isOnline: Boolean,
    onSelectCategory: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(
            title = "lowstream",
            actions = {
                TopBarIconButton(IconKind.SEARCH, contentDescription = "Search", onClick = onOpenSearch)
                TopBarIconButton(IconKind.SETTINGS, contentDescription = "Settings", onClick = onOpenSettings)
            },
        )
        ChipRow(
            items = FeedCategories,
            selectedItem = selectedCategory,
            onSelect = { cat ->
                if (cat == "Subscriptions") onOpenSubscriptions()
                else onSelectCategory(cat)
            },
        )

        if (!isOnline) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.soft)
                    .clickable(role = Role.Button, onClick = onOpenDownloads),
            ) {
                Text(
                    text = "OFFLINE — TAP TO OPEN DOWNLOADS",
                    color = colors.ink,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    letterSpacing = 0.06.em,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                )
                HairlineRule()
            }
        }

        when {
            isLoading && videos.isEmpty() -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item { SkeletonRows(count = 5) }
                }
            }
            error != null && videos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    EmptyState(
                        title = "Feed unavailable",
                        subtitle = error,
                        actionLabel = "Retry",
                        onAction = onRetry,
                    )
                }
            }
            videos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    EmptyState(
                        title = "Nothing here yet",
                        subtitle = "Search for a topic or try another category.",
                        actionLabel = "Refresh",
                        onAction = onRetry,
                    )
                }
            }
            else -> {
                val hero = videos.first()
                val rest = videos.drop(1)
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item(key = "hero_${hero.id}") {
                        HeroItem(video = hero, onClick = { onVideoClick(hero) })
                    }
                    items(rest, key = { it.id }) { video ->
                        VideoRow(video = video, onClick = { onVideoClick(video) })
                    }
                }
            }
        }
    }
}
