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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.data.extractor.YouTubeExtractor
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.uploadGroup
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SkeletonRows
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

@Composable
fun SubscriptionsScreen(
    channels: List<ChannelItem>,
    extractor: YouTubeExtractor,
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    onBack: () -> Unit,
    onChannelClick: (ChannelItem) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    var revision by remember { mutableIntStateOf(0) }
    var videos by remember(channels) { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableIntStateOf(0) }
    LaunchedEffect(channels, revision) {
        loading = true
        failed = 0
        val collected = mutableListOf<VideoItem>()
        for (batch in channels.chunked(4)) {
            val pages = batch.map { channel ->
                async {
                    try {
                        extractor.getChannelLatestVideos(channel.url, forceRefresh = revision > 0)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll()
            failed += pages.count { it == null }
            collected += pages.filterNotNull().flatten()
            videos = collected.distinctBy { it.id }.sortedByDescending { it.uploadedTimestamp }
        }
        loading = false
    }
    val groups = remember(videos) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        videos.groupBy { it.uploadGroup(today, zone) }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(
            title = "Following",
            isSubScreen = true,
            onBack = onBack,
            actions = {
                if (channels.isNotEmpty()) TextButton(enabled = !loading, onClick = { revision++ }) {
                    Text(if (loading) "Loading…" else "Refresh")
                }
            },
        )

        if (channels.isEmpty()) {
            EmptyState(
                title = "No followed creators yet",
                subtitle = "Follow any creator from a video, search, or channel — no account needed.",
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
                        fontSize = 12.sp,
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
            loading && videos.isEmpty() -> LazyColumn { item { SkeletonRows(4) } }
            videos.isEmpty() -> EmptyState(
                if (failed > 0) "Couldn't load subscriptions" else "No uploads",
                if (failed > 0) "Check your connection and retry." else "Check back later.",
                "Refresh", { revision++ },
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (failed > 0) item(key = "subs_partial_warn", contentType = "label") {
                    SectionLabel("Some channels didn't load", uppercase = false)
                }
                groups.forEach { (label, group) ->
                    item(key = "group_$label", contentType = "label") { SectionLabel(label, uppercase = false) }
                    items(group, key = { it.id }, contentType = { "video" }) { v ->
                        VideoRow(video = v, onClick = { onVideoClick(v) }, onQueue = { onQueue(v) }, onMore = { onMore(v) })
                    }
                }
            }
        }
    }
}
