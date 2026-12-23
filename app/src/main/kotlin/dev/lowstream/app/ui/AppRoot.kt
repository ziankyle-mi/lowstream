package dev.lowstream.app.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.lowstream.app.AppContainer
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.LocalPlaylist
import dev.lowstream.app.model.MainTab
import dev.lowstream.app.model.PlaylistSummary
import dev.lowstream.app.model.SearchFilter
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.channel.ChannelScreen
import dev.lowstream.app.ui.components.BottomNav
import dev.lowstream.app.ui.components.MiniPlayer
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.feed.FeedScreen
import dev.lowstream.app.ui.player.AudioPlayerScreen
import dev.lowstream.app.ui.player.PlayerScreen
import dev.lowstream.app.ui.player.UpNextScreen
import dev.lowstream.app.ui.saved.BookmarksScreen
import dev.lowstream.app.ui.saved.DownloadsScreen
import dev.lowstream.app.ui.saved.PlaylistsScreen
import dev.lowstream.app.ui.saved.SavedScreen
import dev.lowstream.app.ui.saved.WatchLaterScreen
import dev.lowstream.app.ui.search.SearchScreen
import dev.lowstream.app.ui.settings.SettingsScreen
import dev.lowstream.app.ui.subs.SubscriptionsScreen
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

sealed interface SubRoute {
    data object Subscriptions : SubRoute
    data class Channel(val channel: ChannelItem) : SubRoute
    data object Downloads : SubRoute
    data object WatchLater : SubRoute
    data object Playlists : SubRoute
    data class PlaylistDetail(val playlist: LocalPlaylist) : SubRoute
    data object Bookmarks : SubRoute
    data object Settings : SubRoute
}

enum class PlayerOverlay {
    COLLAPSED,
    VIDEO,
    AUDIO,
    QUEUE,
}

@Composable
fun AppRoot(
    container: AppContainer,
    onRequestNotificationPermission: () -> Unit,
    initialOverlay: PlayerOverlay = PlayerOverlay.COLLAPSED,
    externalVideoUrl: String? = null,
    onExternalVideoConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val colors = LowstreamThemeTokens.colors
    val snackbarHost = remember { SnackbarHostState() }

    val prefs by container.prefs.state.collectAsState()
    val playback by container.playback.state.collectAsState()
    val subs by container.repo.subscriptions.collectAsState()
    val history by container.repo.history.collectAsState()
    val watchLater by container.repo.watchLater.collectAsState()
    val playlists by container.repo.playlists.collectAsState()
    val bookmarks by container.repo.bookmarks.collectAsState()
    val downloads by container.repo.downloads.collectAsState()

    var selectedTab by remember { mutableStateOf(MainTab.FEED) }
    val subStack = remember { mutableStateListOf<SubRoute>() }
    var overlay by remember { mutableStateOf(initialOverlay) }
    var isFullscreen by remember { mutableStateOf(false) }

    // Feed state
    var feedCategory by remember { mutableStateOf("All") }
    var feedVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var feedLoading by remember { mutableStateOf(true) }
    var feedError by remember { mutableStateOf<String?>(null) }

    // Search state
    var searchQuery by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf(SearchFilter.VIDEOS) }
    var searchVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var searchChannels by remember { mutableStateOf<List<ChannelItem>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var hasSearched by remember { mutableStateOf(false) }

    // Subscriptions feed state
    var subsVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var subsLoading by remember { mutableStateOf(false) }

    // Channel detail state
    var channelVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var channelPlaylists by remember { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
    var channelLoading by remember { mutableStateOf(false) }
    var activeChannelDetail by remember { mutableStateOf<ChannelItem?>(null) }

    // Playlist detail state
    var playlistVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

    // Cache size
    var cacheBytes by remember { mutableStateOf(container.repo.cacheSizeBytes()) }
    val storagePair = remember(downloads) { container.repo.storageStats() }
    val isOnline = remember(feedCategory, feedLoading) { container.isOnline() }

    fun loadFeed(cat: String) {
        scope.launch {
            feedLoading = true
            feedError = null
            runCatching { container.extractor.feedForCategory(cat) }
                .onSuccess { feedVideos = it }
                .onFailure { feedError = it.message ?: "Could not load feed" }
            feedLoading = false
        }
    }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) return
        scope.launch {
            searchLoading = true
            searchError = null
            hasSearched = true
            runCatching { container.extractor.search(q, searchFilter) }
                .onSuccess { (vids, chs) ->
                    searchVideos = vids
                    searchChannels = chs
                }
                .onFailure { searchError = it.message ?: "Search failed" }
            searchLoading = false
        }
    }

    fun loadSubsFeed() {
        scope.launch {
            subsLoading = true
            val all = mutableListOf<VideoItem>()
            for (ch in subs.take(12)) {
                all += container.extractor.getChannelLatestVideos(ch.url, limit = 5)
            }
            subsVideos = all.sortedByDescending { it.uploadedTimestamp }
            subsLoading = false
        }
    }

    fun openChannel(ch: ChannelItem) {
        activeChannelDetail = ch
        channelVideos = emptyList()
        channelPlaylists = emptyList()
        subStack.add(SubRoute.Channel(ch))
        scope.launch {
            channelLoading = true
            runCatching { container.extractor.getChannelDetails(ch.url) }
                .onSuccess { (info, vids, pls) ->
                    activeChannelDetail = info
                    channelVideos = vids
                    channelPlaylists = pls
                }
            channelLoading = false
        }
    }

    fun playVideo(v: VideoItem, startMs: Long = v.lastPositionMs, audioOnly: Boolean = false) {
        container.playback.play(v, startMs = startMs, forceAudioOnly = audioOnly)
        overlay = if (audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
    }

    LaunchedEffect(Unit) {
        loadFeed(feedCategory)
    }

    LaunchedEffect(externalVideoUrl) {
        if (!externalVideoUrl.isNullOrBlank()) {
            val stub = VideoItem(
                id = dev.lowstream.app.model.Formatters.videoIdFromUrl(externalVideoUrl),
                url = externalVideoUrl,
                title = "Loading video…",
                channelName = "",
                channelUrl = "",
            )
            playVideo(stub, startMs = 0L)
            onExternalVideoConsumed()
        }
    }

    // Surface SponsorBlock skip notices subtly
    LaunchedEffect(playback.lastSkipNotice) {
        val msg = playback.lastSkipNotice ?: return@LaunchedEffect
        snackbarHost.showSnackbar(msg, duration = SnackbarDuration.Short)
        container.playback.clearSkipNotice()
    }

    // Fullscreen system bar & orientation toggle
    LaunchedEffect(isFullscreen) {
        val win = activity?.window ?: return@LaunchedEffect
        val insets = WindowCompat.getInsetsController(win, win.decorView)
        if (isFullscreen) {
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            insets.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Update system bar icon polarity with theme
    LaunchedEffect(colors.isDark) {
        val win = activity?.window ?: return@LaunchedEffect
        val insets = WindowCompat.getInsetsController(win, win.decorView)
        insets.isAppearanceLightStatusBars = !colors.isDark
        insets.isAppearanceLightNavigationBars = !colors.isDark
    }

    // Android predictive / system back hierarchy
    BackHandler(enabled = isFullscreen || overlay != PlayerOverlay.COLLAPSED || subStack.isNotEmpty() || selectedTab != MainTab.FEED) {
        when {
            isFullscreen -> isFullscreen = false
            overlay == PlayerOverlay.QUEUE -> overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
            overlay == PlayerOverlay.AUDIO -> overlay = PlayerOverlay.VIDEO
            overlay == PlayerOverlay.VIDEO -> overlay = PlayerOverlay.COLLAPSED
            subStack.isNotEmpty() -> subStack.removeAt(subStack.lastIndex)
            selectedTab != MainTab.FEED -> selectedTab = MainTab.FEED
        }
    }

    val statusPad = if (isFullscreen) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .padding(top = statusPad),
    ) {
        val isWide = maxWidth >= 600.dp && !isFullscreen

        // Reusable primary browse content (Feed / Search / Saved / pushed SubRoutes)
        val browseContent: @Composable (Modifier) -> Unit = { mod ->
            Column(modifier = mod) {
                Box(modifier = Modifier.weight(1f)) {
                    val topSub = subStack.lastOrNull()
                    if (topSub != null) {
                        when (topSub) {
                            SubRoute.Subscriptions -> SubscriptionsScreen(
                                channels = subs,
                                videos = subsVideos,
                                isLoading = subsLoading,
                                onBack = { subStack.removeAt(subStack.lastIndex) },
                                onRefresh = ::loadSubsFeed,
                                onChannelClick = ::openChannel,
                                onVideoClick = { playVideo(it) },
                            )
                            is SubRoute.Channel -> {
                                val ch = activeChannelDetail ?: topSub.channel
                                val isSub = subs.any { it.url == ch.url }
                                ChannelScreen(
                                    channel = ch,
                                    videos = channelVideos,
                                    playlists = channelPlaylists,
                                    isSubscribed = isSub,
                                    isLoading = channelLoading,
                                    onBack = { subStack.removeAt(subStack.lastIndex) },
                                    onSearchClick = {
                                        subStack.clear()
                                        selectedTab = MainTab.SEARCH
                                    },
                                    onToggleSubscribe = {
                                        scope.launch {
                                            val added = container.repo.toggleSubscription(ch)
                                            val res = snackbarHost.showSnackbar(
                                                if (added) "Subscribed to ${ch.name}" else "Unsubscribed from ${ch.name}",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                container.repo.toggleSubscription(ch)
                                            }
                                        }
                                    },
                                    onVideoClick = { playVideo(it) },
                                )
                            }
                            SubRoute.Downloads -> DownloadsScreen(
                                downloads = downloads,
                                offlineBytes = storagePair.first,
                                freeBytes = storagePair.second,
                                onBack = { subStack.removeAt(subStack.lastIndex) },
                                onPlay = { playVideo(it) },
                                onDelete = { dl ->
                                    scope.launch {
                                        container.repo.deleteDownload(dl.video.id)
                                        snackbarHost.showSnackbar("Removed offline copy", duration = SnackbarDuration.Short)
                                    }
                                },
                            )
                            SubRoute.WatchLater -> WatchLaterScreen(
                                videos = watchLater,
                                onBack = { subStack.removeAt(subStack.lastIndex) },
                                onPlay = { playVideo(it) },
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
                                onBack = { subStack.removeAt(subStack.lastIndex) },
                                onCreatePlaylist = { name -> scope.launch { container.repo.createPlaylist(name) } },
                                onOpenPlaylist = { pl ->
                                    scope.launch {
                                        playlistVideos = container.repo.getPlaylistVideos(pl.id)
                                        subStack.add(SubRoute.PlaylistDetail(pl))
                                    }
                                },
                            )
                            is SubRoute.PlaylistDetail -> Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
                                TopBar(title = topSub.playlist.name, isSubScreen = true, onBack = { subStack.removeAt(subStack.lastIndex) })
                                if (playlistVideos.isEmpty()) {
                                    EmptyState("Empty playlist", "Save videos here from the player.")
                                } else {
                                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                                        items(playlistVideos, key = { it.id }) { v ->
                                            VideoRow(video = v, onClick = { playVideo(v) })
                                        }
                                    }
                                }
                            }
                            SubRoute.Bookmarks -> BookmarksScreen(
                                bookmarks = bookmarks,
                                onBack = { subStack.removeAt(subStack.lastIndex) },
                                onJump = { bm -> playVideo(bm.video, startMs = bm.positionMs, audioOnly = true) },
                                onDelete = { bm -> scope.launch { container.repo.deleteBookmark(bm.id) } },
                            )
                            SubRoute.Settings -> SettingsScreen(
                                prefs = prefs,
                                cacheBytes = cacheBytes,
                                onBack = { subStack.removeAt(subStack.lastIndex) },
                                onCycleQuality = {
                                    val cycle = listOf("720p", "1080p", "1440p")
                                    val next = cycle[(cycle.indexOf(prefs.defaultQuality) + 1) % cycle.size]
                                    container.prefs.setDefaultQuality(next)
                                },
                                onBackgroundAudioChange = container.prefs::setBackgroundAudio,
                                onSponsorBlockChange = container.prefs::setSponsorBlockEnabled,
                                onThemeModeChange = container.prefs::setThemeMode,
                                onExportSubscriptions = {
                                    val opml = container.repo.exportSubscriptionsOpml()
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/xml"
                                        putExtra(Intent.EXTRA_SUBJECT, "lowstream-subscriptions.opml")
                                        putExtra(Intent.EXTRA_TEXT, opml)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Export subscriptions"))
                                },
                                onClearCache = {
                                    scope.launch {
                                        container.repo.clearCache()
                                        cacheBytes = container.repo.cacheSizeBytes()
                                        snackbarHost.showSnackbar("Cache cleared", duration = SnackbarDuration.Short)
                                    }
                                },
                            )
                        }
                    } else {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                            label = "tabSwitch",
                        ) { tab ->
                            when (tab) {
                                MainTab.FEED -> FeedScreen(
                                    selectedCategory = feedCategory,
                                    videos = feedVideos,
                                    isLoading = feedLoading,
                                    error = feedError,
                                    isOnline = isOnline,
                                    onSelectCategory = { cat ->
                                        feedCategory = cat
                                        loadFeed(cat)
                                    },
                                    onOpenSearch = { selectedTab = MainTab.SEARCH },
                                    onOpenSettings = {
                                        cacheBytes = container.repo.cacheSizeBytes()
                                        subStack.add(SubRoute.Settings)
                                    },
                                    onOpenSubscriptions = {
                                        subStack.add(SubRoute.Subscriptions)
                                        loadSubsFeed()
                                    },
                                    onOpenDownloads = { subStack.add(SubRoute.Downloads) },
                                    onVideoClick = { playVideo(it) },
                                    onRetry = { loadFeed(feedCategory) },
                                )
                                MainTab.SEARCH -> SearchScreen(
                                    query = searchQuery,
                                    filter = searchFilter,
                                    videos = searchVideos,
                                    channels = searchChannels,
                                    isLoading = searchLoading,
                                    error = searchError,
                                    hasSearched = hasSearched,
                                    onQueryChange = { searchQuery = it },
                                    onFilterChange = { f ->
                                        searchFilter = f
                                        if (hasSearched) runSearch()
                                    },
                                    onSubmitSearch = ::runSearch,
                                    onVideoClick = { playVideo(it) },
                                    onChannelClick = ::openChannel,
                                )
                                MainTab.SAVED -> SavedScreen(
                                    history = history,
                                    downloadsCount = downloads.count { it.status == DownloadStatus.COMPLETED },
                                    watchLaterCount = watchLater.size,
                                    playlistsCount = playlists.size,
                                    bookmarksCount = bookmarks.size,
                                    offlineBytes = storagePair.first,
                                    freeBytes = storagePair.second,
                                    onHistoryVideoClick = { playVideo(it, startMs = it.lastPositionMs) },
                                    onOpenDownloads = { subStack.add(SubRoute.Downloads) },
                                    onOpenWatchLater = { subStack.add(SubRoute.WatchLater) },
                                    onOpenPlaylists = { subStack.add(SubRoute.Playlists) },
                                    onOpenBookmarks = { subStack.add(SubRoute.Bookmarks) },
                                )
                            }
                        }
                    }
                }

                // Mini player docked above bottom nav on phones (or when collapsed)
                val active = playback.activeVideo
                if (!isWide && active != null && overlay == PlayerOverlay.COLLAPSED) {
                    val progress = if (playback.durationMs > 0L) playback.positionMs.toFloat() / playback.durationMs.toFloat() else 0f
                    val miniBottomPad = if (subStack.isEmpty()) 0.dp else {
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    }
                    MiniPlayer(
                        video = active,
                        isPlaying = playback.isPlaying,
                        progress = progress,
                        onOpen = { overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO },
                        onTogglePlay = container.playback::togglePlayPause,
                        onClose = container.playback::stopAndDismiss,
                        modifier = Modifier.padding(bottom = miniBottomPad),
                    )
                }

                if (subStack.isEmpty()) {
                    BottomNav(
                        selectedTab = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                }
            }
        }

        val playerContent: @Composable () -> Unit = {
            val active = playback.activeVideo
            if (active != null) {
                val isSub = subs.any { it.url == active.channelUrl }
                val isSaved = watchLater.any { it.id == active.id }
                val isDl = downloads.any { it.video.id == active.id && it.status == DownloadStatus.COMPLETED }

                when (overlay) {
                    PlayerOverlay.AUDIO -> AudioPlayerScreen(
                        playback = playback,
                        onCollapse = { overlay = PlayerOverlay.VIDEO },
                        onOpenQueue = { overlay = PlayerOverlay.QUEUE },
                        onTogglePlay = container.playback::togglePlayPause,
                        onSeek = container.playback::seekTo,
                        onSkipBack10 = { container.playback.seekBy(-10_000L) },
                        onSkipForward10 = { container.playback.seekBy(10_000L) },
                        onPrev = container.playback::playPreviousInQueue,
                        onNext = container.playback::playNextInQueue,
                        onBookmark = {
                            scope.launch {
                                container.repo.addBookmark(active, playback.positionMs)
                                snackbarHost.showSnackbar("Bookmarked timestamp", duration = SnackbarDuration.Short)
                            }
                        },
                    )
                    PlayerOverlay.QUEUE -> UpNextScreen(
                        playback = playback,
                        onClose = { overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO },
                        onPlayItem = { playVideo(it, startMs = 0L) },
                        onMoveUp = { idx -> container.playback.moveQueueItem(idx, idx - 1) },
                        onMoveDown = { idx -> container.playback.moveQueueItem(idx, idx + 1) },
                        onRemove = container.playback::removeFromQueue,
                    )
                    else -> PlayerScreen(
                        playback = playback,
                        player = container.playback.mediaController,
                        prefs = prefs,
                        isSubscribed = isSub,
                        isSaved = isSaved,
                        isDownloaded = isDl,
                        isFullscreen = isFullscreen,
                        onCollapse = {
                            isFullscreen = false
                            overlay = PlayerOverlay.COLLAPSED
                        },
                        onToggleFullscreen = { isFullscreen = !isFullscreen },
                        onTogglePlay = container.playback::togglePlayPause,
                        onSeek = container.playback::seekTo,
                        onChapterClick = container.playback::seekTo,
                        onChannelClick = {
                            if (active.channelUrl.isNotBlank()) {
                                overlay = PlayerOverlay.COLLAPSED
                                openChannel(
                                    ChannelItem(
                                        id = active.channelUrl.hashCode().toUInt().toString(16),
                                        url = active.channelUrl,
                                        name = active.channelName,
                                        avatarUrl = active.channelAvatarUrl,
                                    ),
                                )
                            }
                        },
                        onToggleSubscribe = {
                            if (active.channelUrl.isNotBlank()) {
                                scope.launch {
                                    val ch = ChannelItem(
                                        id = active.channelUrl.hashCode().toUInt().toString(16),
                                        url = active.channelUrl,
                                        name = active.channelName,
                                        avatarUrl = active.channelAvatarUrl,
                                    )
                                    val added = container.repo.toggleSubscription(ch)
                                    snackbarHost.showSnackbar(
                                        if (added) "Subscribed to ${ch.name}" else "Unsubscribed",
                                        duration = SnackbarDuration.Short,
                                    )
                                }
                            }
                        },
                        onOpenAudioPlayer = {
                            container.playback.setAudioOnly(true)
                            overlay = PlayerOverlay.AUDIO
                        },
                        onOpenPlaybackSettings = {},
                        onOpenQueue = { overlay = PlayerOverlay.QUEUE },
                        onDownload = {
                            onRequestNotificationPermission()
                            container.startDownload(active, audioOnly = playback.audioOnly)
                            scope.launch {
                                snackbarHost.showSnackbar("Download started", duration = SnackbarDuration.Short)
                            }
                        },
                        onToggleSave = {
                            scope.launch {
                                val saved = container.repo.toggleWatchLater(active)
                                val res = snackbarHost.showSnackbar(
                                    if (saved) "Saved to Watch Later" else "Removed from Watch Later",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short,
                                )
                                if (res == SnackbarResult.ActionPerformed) container.repo.toggleWatchLater(active)
                            }
                        },
                        onSelectSpeed = container.playback::setSpeed,
                        onSelectQuality = container.playback::setQuality,
                        onBackgroundAudioChange = container.prefs::setBackgroundAudio,
                        onSponsorBlockChange = container.prefs::setSponsorBlockEnabled,
                        onRetry = { playVideo(active, startMs = playback.positionMs) },
                    )
                }
            }
        }

        if (isWide && playback.activeVideo != null) {
            // Tablet / foldable two-pane Feed + Player (>= 600dp)
            Row(modifier = Modifier.fillMaxSize()) {
                browseContent(Modifier.weight(1f).fillMaxHeight())
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.rule))
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    playerContent()
                }
            }
        } else {
            browseContent(Modifier.fillMaxSize())
            if (playback.activeVideo != null && overlay != PlayerOverlay.COLLAPSED) {
                playerContent()
            }
        }

        // Flat editorial Snackbar
        SnackbarHost(
            hostState = snackbarHost,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp, start = 22.dp, end = 22.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = colors.ink,
                contentColor = colors.surface,
                actionColor = colors.surface,
            )
        }
    }
}
