package dev.lowstream.app.ui.saved

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import dev.lowstream.app.data.db.LocalRepository
import dev.lowstream.app.data.extractor.YouTubeExtractor
import dev.lowstream.app.model.*
import dev.lowstream.app.ui.BrowseState
import dev.lowstream.app.ui.MoreResults
import dev.lowstream.app.ui.components.*
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSheet(
    playlists: List<LocalPlaylist>,
    saved: Boolean,
    onWatchLater: () -> Unit,
    onCreate: (String) -> Unit,
    onSelect: (LocalPlaylist) -> Unit,
    close: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = close, containerColor = LowstreamThemeTokens.colors.surface) {
        NavRow(if (saved) "Remove from Watch Later" else "Watch Later", onClick = onWatchLater)
        Box(Modifier.fillMaxHeight(.7f).imePadding()) {
            PlaylistsScreen(playlists, close, onCreate, onSelect, choosing = true)
        }
    }
}

@Composable
fun PlaylistDetail(
    repo: LocalRepository, extractor: YouTubeExtractor, local: LocalPlaylist?, remote: PlaylistSummary?,
    back: () -> Unit, play: (VideoItem) -> Unit, queue: (VideoItem) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(local, remote) { BrowseState(scope) }
    var confirm by remember { mutableStateOf(false) }
    fun refresh() {
        state.load {
            if (remote != null) extractor.playlist(remote.url)
            else dev.lowstream.app.data.extractor.Results(repo.getPlaylistVideos(requireNotNull(local).id))
        }
    }
    LaunchedEffect(state) { refresh() }
    Column(Modifier.fillMaxSize()) {
        TopBar(title = local?.name ?: remote?.name.orEmpty(), isSubScreen = true, onBack = back, actions = {
            if (local != null) TextButton(onClick = { confirm = true }) { Text("Delete") }
        })
        when {
            state.loading && state.results.next == null -> SkeletonRows(3)
            state.failed && state.results.next == null -> EmptyState("Playlist unavailable", "Try loading it again.", "Retry", ::refresh)
            state.results.videos.isEmpty() && state.results.next == null -> EmptyState("Empty playlist",
                if (local != null) "Choose Save in the player to add videos." else "No public videos.")
            else -> LazyColumn {
                items(state.results.videos, key = { it.id }) { video ->
                    VideoRow(video, onClick = { play(video) }, onQueue = { queue(video) }, trailing = {
                        if (local != null) TopBarIconButton(IconKind.CLOSE, "Remove ${video.title}") {
                            scope.launch {
                                repo.removeFromPlaylist(local.id, video.id)
                                refresh()
                            }
                        }
                    })
                }
                item { MoreResults(state) }
            }
        }
    }
    if (confirm && local != null) {
        AlertDialog(
            onDismissRequest = { confirm = false }, title = { Text("Delete “${local.name}”?") },
            confirmButton = { TextButton(onClick = {
                confirm = false
                scope.launch { repo.deletePlaylist(local.id); back() }
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
