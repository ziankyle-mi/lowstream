package dev.lowstream.app.ui.saved

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.HistoryStrip
import dev.lowstream.app.ui.components.NavRow
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.StorageBar
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun SavedScreen(
    history: List<VideoItem>,
    downloadsCount: Int,
    watchLaterCount: Int,
    playlistsCount: Int,
    bookmarksCount: Int,
    offlineBytes: Long,
    freeBytes: Long,
    onHistoryVideoClick: (VideoItem) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenBookmarks: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            if (history.isNotEmpty()) {
                SectionLabel("Recent", uppercase = false)
                HistoryStrip(items = history.take(10), onClick = onHistoryVideoClick)
                Spacer(Modifier.height(16.dp))
                HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.55f)
            }

            NavRow(
                title = "Downloads",
                trailingText = "$downloadsCount",
                onClick = onOpenDownloads,
            )
            NavRow(
                title = "Watch Later",
                trailingText = "$watchLaterCount",
                onClick = onOpenWatchLater,
            )
            NavRow(
                title = "Playlists",
                trailingText = "$playlistsCount",
                onClick = onOpenPlaylists,
            )
            NavRow(
                title = "Audio Bookmarks",
                trailingText = "$bookmarksCount",
                onClick = onOpenBookmarks,
            )

            StorageBar(offlineBytes = offlineBytes, freeBytes = freeBytes)
            Spacer(Modifier.height(24.dp))
        }
    }
}
