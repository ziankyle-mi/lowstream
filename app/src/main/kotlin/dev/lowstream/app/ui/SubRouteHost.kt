package dev.lowstream.app.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.lowstream.app.AppContainer
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.BookmarkItem
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.DownloadItem
import dev.lowstream.app.model.LocalPlaylist
import dev.lowstream.app.model.PlaylistSummary
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.channel.ChannelScreen
import dev.lowstream.app.ui.saved.BookmarksScreen
import dev.lowstream.app.ui.saved.DownloadsScreen
import dev.lowstream.app.ui.saved.PlaylistDetail
import dev.lowstream.app.ui.saved.PlaylistsScreen
import dev.lowstream.app.ui.saved.WatchLaterScreen
import dev.lowstream.app.ui.settings.SettingsScreen
import dev.lowstream.app.ui.subs.SubscriptionsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SubRoute {
    data object Subscriptions : SubRoute
    data class Channel(val channel: ChannelItem) : SubRoute
    data object Downloads : SubRoute
    data object WatchLater : SubRoute
    data object Playlists : SubRoute
    data class LocalPlaylistDetail(val playlist: LocalPlaylist) : SubRoute
    data class PublicPlaylist(val playlist: PlaylistSummary) : SubRoute
    data object Bookmarks : SubRoute
    data object Settings : SubRoute
}

@Composable
fun SubRouteHost(
    route: SubRoute,
    container: AppContainer,
    scope: CoroutineScope,
    snackbarHost: SnackbarHostState,
    prefs: AppPrefs,
    subs: List<ChannelItem>,
    historyCount: Int,
    notInterestedCount: Int,
    watchLater: List<VideoItem>,
    playlists: List<LocalPlaylist>,
    bookmarks: List<BookmarkItem>,
    downloads: List<DownloadItem>,
    storagePair: Pair<Long, Long>,
    cacheBytes: Long,
    onCacheBytesUpdated: (Long) -> Unit,
    onPop: () -> Unit,
    onPush: (SubRoute) -> Unit,
    onOpenSearch: () -> Unit,
    onPlayVideo: (VideoItem, Long, Boolean) -> Unit,
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    onToggleSubscription: (ChannelItem) -> Unit,
    onHistoryCleared: () -> Unit,
    onNotInterestedCleared: () -> Unit,
) {
    when (route) {
        SubRoute.Subscriptions -> SubscriptionsScreen(
            channels = subs,
            extractor = container.extractor,
            onBack = onPop,
            onChannelClick = { onPush(SubRoute.Channel(it)) },
            onVideoClick = { onPlayVideo(it, it.lastPositionMs, false) },
            onQueue = onQueue,
            onMore = onMore,
        )
        is SubRoute.Channel -> {
            val channelScope = rememberCoroutineScope()
            val currentChannel = route.channel
            val state = remember(route) { BrowseState(channelScope) }
            var ch by remember(route) { mutableStateOf(currentChannel) }
            var channelPlaylists by remember(route) { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
            fun refresh() {
                val url = currentChannel.url
                state.load {
                    val (info, page, lists) = container.extractor.getChannelDetails(url)
                    currentCoroutineContext().ensureActive()
                    ch = info
                    channelPlaylists = lists
                    page
                }
            }
            LaunchedEffect(state) { refresh() }
            val isSub = subs.any { it.url == ch.url }
            ChannelScreen(
                channel = ch,
                state = state,
                onRetry = ::refresh,
                onPlaylist = { onPush(SubRoute.PublicPlaylist(it)) },
                onQueue = onQueue,
                onMore = onMore,
                playlists = channelPlaylists,
                isSubscribed = isSub,
                onBack = onPop,
                onSearchClick = onOpenSearch,
                onToggleSubscribe = { onToggleSubscription(ch) },
                onVideoClick = { onPlayVideo(it, it.lastPositionMs, false) },
            )
        }
        SubRoute.Downloads -> DownloadsScreen(
            downloads = downloads,
            offlineBytes = storagePair.first,
            freeBytes = storagePair.second,
            onBack = onPop,
            onPlay = { onPlayVideo(it.video, it.video.lastPositionMs, it.isAudioOnly) },
            onRetry = { container.startDownload(it.video, it.isAudioOnly) },
            onDelete = { container.removeDownload(it.video.id) },
        )
        SubRoute.WatchLater -> WatchLaterScreen(
            videos = watchLater,
            onBack = onPop,
            onPlay = { onPlayVideo(it, it.lastPositionMs, false) },
            onRemove = { v ->
                scope.launch {
                    container.repo.toggleWatchLater(v)
                    val res = snackbarHost.showSnackbar("Removed from Watch Later", actionLabel = "Undo")
                    if (res == SnackbarResult.ActionPerformed) container.repo.toggleWatchLater(v)
                }
            },
        )
        SubRoute.Playlists -> PlaylistsScreen(
            playlists = playlists,
            onBack = onPop,
            onCreatePlaylist = { name -> scope.launch { container.repo.createPlaylist(name) } },
            onOpenPlaylist = { onPush(SubRoute.LocalPlaylistDetail(it)) },
        )
        is SubRoute.LocalPlaylistDetail, is SubRoute.PublicPlaylist -> PlaylistDetail(
            repo = container.repo,
            extractor = container.extractor,
            local = (route as? SubRoute.LocalPlaylistDetail)?.playlist,
            remote = (route as? SubRoute.PublicPlaylist)?.playlist,
            back = onPop,
            play = { onPlayVideo(it, it.lastPositionMs, false) },
            queue = onQueue,
            onMore = onMore,
        )
        SubRoute.Bookmarks -> BookmarksScreen(
            bookmarks = bookmarks,
            onBack = onPop,
            onJump = { bm -> onPlayVideo(bm.video, bm.positionMs, true) },
            onDelete = { bm -> scope.launch { container.repo.deleteBookmark(bm.id) } },
        )
        SubRoute.Settings -> SettingsScreen(
            prefs = prefs,
            cacheBytes = cacheBytes,
            historyCount = historyCount,
            notInterestedCount = notInterestedCount,
            onBack = onPop,
            onSelectQuality = container.prefs::setDefaultQuality,
            onBackgroundAudioChange = container.prefs::setBackgroundAudio,
            onSponsorBlockChange = container.prefs::setSponsorBlockEnabled,
            onThemeModeChange = container.prefs::setThemeMode,
            onThemePaletteChange = container.prefs::setThemePalette,
            onThemeAccentChange = container.prefs::setThemeAccent,
            onClearHistory = {
                scope.launch {
                    container.repo.clearHistory()
                    onHistoryCleared()
                    snackbarHost.showSnackbar("Watch history cleared", duration = SnackbarDuration.Short)
                }
            },
            onClearNotInterested = {
                scope.launch {
                    container.repo.clearNotInterested()
                    onNotInterestedCleared()
                    snackbarHost.showSnackbar("Hidden videos reset", duration = SnackbarDuration.Short)
                }
            },
            onClearCache = {
                scope.launch {
                    container.repo.clearCache()
                    onCacheBytesUpdated(withContext(Dispatchers.IO) { container.repo.cacheSizeBytes() })
                    snackbarHost.showSnackbar("Cache cleared", duration = SnackbarDuration.Short)
                }
            },
        )
    }
}
