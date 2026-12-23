package dev.lowstream.app.ui

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lowstream.app.AppContainer
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.LocalPlaylist
import dev.lowstream.app.model.MainTab
import dev.lowstream.app.model.PlaylistSummary
import dev.lowstream.app.model.SearchFilter
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.knownId
import dev.lowstream.app.model.subscriptionsOpml
import dev.lowstream.app.ui.channel.ChannelScreen
import dev.lowstream.app.ui.components.BottomNav
import dev.lowstream.app.ui.components.MiniPlayer
import dev.lowstream.app.ui.components.SideNav
import dev.lowstream.app.ui.feed.FeedScreen
import dev.lowstream.app.ui.player.PlayerHost
import dev.lowstream.app.ui.saved.BookmarksScreen
import dev.lowstream.app.ui.saved.DownloadsScreen
import dev.lowstream.app.ui.saved.PlaylistDetail
import dev.lowstream.app.ui.saved.PlaylistsScreen
import dev.lowstream.app.ui.saved.SaveSheet
import dev.lowstream.app.ui.saved.SavedScreen
import dev.lowstream.app.ui.saved.WatchLaterScreen
import dev.lowstream.app.ui.search.SearchScreen
import dev.lowstream.app.ui.settings.SettingsScreen
import dev.lowstream.app.ui.subs.SubscriptionsScreen
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlinx.coroutines.CancellationException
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
    inPip: Boolean,
    openPlayer: Boolean,
    onPlayerOpened: () -> Unit,
    externalVideoUrl: String? = null,
    onExternalVideoConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val colors = LowstreamThemeTokens.colors
    val snackbarHost = remember { SnackbarHostState() }

    val prefs by container.prefs.state.collectAsStateWithLifecycle()
    val playback by container.playback.state.collectAsStateWithLifecycle()
    val subs by container.repo.subscriptions.collectAsStateWithLifecycle()
    val history by container.repo.history.collectAsStateWithLifecycle()
    val watchLater by container.repo.watchLater.collectAsStateWithLifecycle()
    val playlists by container.repo.playlists.collectAsStateWithLifecycle()
    val bookmarks by container.repo.bookmarks.collectAsStateWithLifecycle()
    val downloads by container.repo.downloads.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.FEED) }
    val subStack = remember { mutableStateListOf<SubRoute>() }
    val tabStates = rememberSaveableStateHolder()
    var overlay by remember { mutableStateOf(PlayerOverlay.COLLAPSED) }
    var saving by remember { mutableStateOf<VideoItem?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val channels = subs.map { channel ->
                        if (channel.knownId() != null) channel else channel.copy(id = container.extractor.channelId(channel.url))
                    }
                    val xml = subscriptionsOpml(channels)
                    requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(xml) }
                }
                snackbarHost.showSnackbar("Subscriptions exported")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarHost.showSnackbar("Couldn't save subscriptions. Check your connection and retry.")
            }
        }
    }
    var isFullscreen by remember { mutableStateOf(false) }

    var feedCategory by rememberSaveable { mutableStateOf("All") }
    val feed = remember { BrowseState(scope) }
    val search = remember { BrowseState(scope) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchFilter by rememberSaveable { mutableStateOf(SearchFilter.VIDEOS) }
    var submitted by rememberSaveable { mutableStateOf("") }
    val isOnline by container.online.collectAsStateWithLifecycle(initialValue = remember { container.isOnline() })
    var cacheBytes by remember { mutableStateOf(0L) }
    val storagePair by produceState(0L to 0L, downloads) {
        value = withContext(Dispatchers.IO) { container.repo.storageStats() }
    }

    fun loadFeed(category: String) {
        feedCategory = category
        feed.load { dev.lowstream.app.data.extractor.Results(container.extractor.feedForCategory(category)) }
    }

    fun runSearch() {
        val query = searchQuery.trim()
        if (query.isEmpty()) return
        submitted = query
        val filter = searchFilter
        search.load { container.extractor.search(query, filter) }
    }

    fun openChannel(ch: ChannelItem) {
        subStack.add(SubRoute.Channel(ch))
    }

    fun playVideo(v: VideoItem, startMs: Long = history.firstOrNull { it.id == v.id }?.lastPositionMs
        ?: v.lastPositionMs, audioOnly: Boolean = false) {
        val audio = audioOnly || downloads.any {
            it.video.id == v.id && it.status == DownloadStatus.COMPLETED && it.isAudioOnly && !isOnline
        }
        container.playback.play(v, startMs = startMs, forceAudioOnly = audio)
        overlay = if (audio) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
    }

    fun queue(video: VideoItem) {
        if (playback.activeVideo == null) {
            playVideo(video)
        } else if (playback.queue.none { it.id == video.id }) {
            container.playback.addToQueue(video)
            scope.launch { snackbarHost.showSnackbar("Added to Up Next") }
        } else scope.launch { snackbarHost.showSnackbar("Already in Up Next") }
    }

    fun backToVideo() {
        if (playback.audioFile && !isOnline) {
            overlay = PlayerOverlay.COLLAPSED
            return
        }
        container.playback.setAudioOnly(false)
        overlay = PlayerOverlay.VIDEO
    }

    fun toggleSubscription(channel: ChannelItem) {
        scope.launch {
            if (!container.repo.toggleSubscription(channel)) {
                snackbarHost.currentSnackbarData?.dismiss()
                val choice = snackbarHost.showSnackbar("Unsubscribed from ${channel.name}", actionLabel = "Undo",
                    duration = SnackbarDuration.Short)
                if (choice == SnackbarResult.ActionPerformed && !container.repo.isSubscribed(channel.url)) {
                    container.repo.toggleSubscription(channel)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        loadFeed(feedCategory)
        if (submitted.isNotEmpty()) runSearch()
    }
    LaunchedEffect(openPlayer) {
        if (openPlayer) {
            if (playback.activeVideo != null) overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
            onPlayerOpened()
        }
    }
    LaunchedEffect(subStack.lastOrNull()) {
        if (subStack.lastOrNull() == SubRoute.Settings) {
            cacheBytes = withContext(Dispatchers.IO) { container.repo.cacheSizeBytes() }
        }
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
            overlay == PlayerOverlay.QUEUE -> overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
            isFullscreen -> isFullscreen = false
            overlay == PlayerOverlay.AUDIO -> backToVideo()
            overlay == PlayerOverlay.VIDEO -> overlay = PlayerOverlay.COLLAPSED
            subStack.isNotEmpty() -> subStack.removeAt(subStack.lastIndex)
            selectedTab != MainTab.FEED -> selectedTab = MainTab.FEED
        }
    }

    val full = isFullscreen || inPip

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .then(if (full) Modifier else Modifier.safeDrawingPadding()),
    ) {
        val useRail = maxWidth >= 600.dp && maxHeight >= 480.dp && !full
        val isWide = maxWidth >= 840.dp && useRail && overlay != PlayerOverlay.COLLAPSED

        // Reusable primary browse content (Feed / Search / Saved / pushed SubRoutes)
        val browseContent: @Composable (Modifier) -> Unit = { mod ->
            Row(modifier = mod) {
                if (useRail && subStack.isEmpty()) SideNav(selectedTab) { selectedTab = it }
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f)) {
                        val topSub = subStack.lastOrNull()
                        if (topSub != null) {
                            when (topSub) {
                                SubRoute.Subscriptions -> SubscriptionsScreen(
                                    channels = subs,
                                    extractor = container.extractor,
                                    onBack = { subStack.removeAt(subStack.lastIndex) },
                                    onChannelClick = ::openChannel,
                                    onVideoClick = { playVideo(it) },
                                    onQueue = ::queue,
                                )
                                is SubRoute.Channel -> {
                                    val channelScope = rememberCoroutineScope()
                                    val currentChannel = topSub.channel
                                    val state = remember(topSub) { BrowseState(channelScope) }
                                    var ch by remember(topSub) { mutableStateOf(currentChannel) }
                                    var channelPlaylists by remember(topSub) { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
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
                                        onPlaylist = { subStack.add(SubRoute.PublicPlaylist(it)) },
                                        onQueue = ::queue,
                                        playlists = channelPlaylists,
                                        isSubscribed = isSub,
                                        onBack = { subStack.removeAt(subStack.lastIndex) },
                                        onSearchClick = {
                                            subStack.clear()
                                            selectedTab = MainTab.SEARCH
                                        },
                                        onToggleSubscribe = { toggleSubscription(ch) },
                                        onVideoClick = { playVideo(it) },
                                    )
                                }
                                SubRoute.Downloads -> DownloadsScreen(
                                    downloads = downloads,
                                    offlineBytes = storagePair.first,
                                    freeBytes = storagePair.second,
                                    onBack = { subStack.removeAt(subStack.lastIndex) },
                                    onPlay = { playVideo(it.video, audioOnly = it.isAudioOnly) },
                                    onRetry = { container.startDownload(it.video, it.isAudioOnly) },
                                    onDelete = { container.removeDownload(it.video.id) },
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
                                    onOpenPlaylist = { subStack.add(SubRoute.LocalPlaylistDetail(it)) },
                                )
                                is SubRoute.LocalPlaylistDetail, is SubRoute.PublicPlaylist -> PlaylistDetail(
                                    container.repo, container.extractor,
                                    (topSub as? SubRoute.LocalPlaylistDetail)?.playlist,
                                    (topSub as? SubRoute.PublicPlaylist)?.playlist,
                                    back = { subStack.removeAt(subStack.lastIndex) },
                                    play = { playVideo(it) }, queue = ::queue,
                                )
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
                                    onSelectQuality = container.prefs::setDefaultQuality,
                                    onBackgroundAudioChange = container.prefs::setBackgroundAudio,
                                    onSponsorBlockChange = container.prefs::setSponsorBlockEnabled,
                                    onThemeModeChange = container.prefs::setThemeMode,
                                    onExportSubscriptions = { export.launch("lowstream-subscriptions.opml") },
                                    onClearCache = {
                                        scope.launch {
                                            container.repo.clearCache()
                                            cacheBytes = withContext(Dispatchers.IO) { container.repo.cacheSizeBytes() }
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
                                tabStates.SaveableStateProvider(tab) {
                                    when (tab) {
                                        MainTab.FEED -> FeedScreen(
                                            selectedCategory = feedCategory,
                                            videos = feed.results.videos,
                                            isLoading = feed.loading,
                                            error = if (feed.failed) "Check your connection and try again." else null,
                                            isOnline = isOnline,
                                            onSelectCategory = ::loadFeed,
                                            onQueue = ::queue,
                                            onOpenSettings = {
                                                subStack.add(SubRoute.Settings)
                                            },
                                            onOpenSubscriptions = {
                                                subStack.add(SubRoute.Subscriptions)
                                            },
                                            onOpenDownloads = { subStack.add(SubRoute.Downloads) },
                                            onVideoClick = { playVideo(it) },
                                            onRetry = { loadFeed(feedCategory) },
                                        )
                                        MainTab.SEARCH -> SearchScreen(
                                            query = searchQuery,
                                            filter = searchFilter,
                                            state = search,
                                            onQueue = ::queue,
                                            hasSearched = submitted.isNotEmpty(),
                                            onQueryChange = {
                                                searchQuery = it
                                                if (it.trim() != submitted) {
                                                    submitted = ""
                                                    search.clear()
                                                }
                                            },
                                            onFilterChange = { f ->
                                                searchFilter = f
                                                if (submitted.isNotEmpty()) runSearch()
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
                    }

                    // Mini player docked above bottom nav on phones (or when collapsed)
                    val active = playback.activeVideo
                    if (active != null && overlay == PlayerOverlay.COLLAPSED) {
                        val progress = if (playback.durationMs > 0L) playback.positionMs.toFloat() / playback.durationMs.toFloat() else 0f
                        MiniPlayer(
                            video = active,
                            isPlaying = playback.isPlaying,
                            progress = progress,
                            onOpen = { overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO },
                            onTogglePlay = container.playback::togglePlayPause,
                            onClose = container.playback::stopAndDismiss,
                        )
                    }

                    if (!useRail && subStack.isEmpty()) {
                        BottomNav(
                            selectedTab = selectedTab,
                            onSelect = { selectedTab = it },
                        )
                    }
                }
            }
        }

        val playerContent: @Composable () -> Unit = {
            PlayerHost(
                container = container,
                playback = playback,
                overlay = overlay,
                onOverlay = { overlay = it },
                isFullscreen = isFullscreen,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                inPip = inPip,
                isOnline = isOnline,
                onRequestNotificationPermission = onRequestNotificationPermission,
                backToVideo = ::backToVideo,
                playVideo = ::playVideo,
                openChannel = ::openChannel,
                toggleSubscription = ::toggleSubscription,
                onDownloads = {
                    if (subStack.lastOrNull() != SubRoute.Downloads) subStack.add(SubRoute.Downloads)
                },
                onSave = { saving = it },
            )
        }

        if (isWide && playback.activeVideo != null) {
            // Keep enough width for both the browser and player.
            Row(modifier = Modifier.fillMaxSize()) {
                browseContent(Modifier.weight(1f).fillMaxHeight())
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.rule))
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    playerContent()
                }
            }
        } else {
            if (playback.activeVideo != null && (full || overlay != PlayerOverlay.COLLAPSED)) {
                playerContent()
            } else {
                browseContent(Modifier.fillMaxSize())
            }
        }

        saving?.let { video ->
            if (!inPip) SaveSheet(
                playlists = playlists,
                saved = watchLater.any { it.id == video.id },
                onWatchLater = {
                    saving = null
                    scope.launch { container.repo.toggleWatchLater(video) }
                },
                onCreate = { name ->
                    saving = null
                    scope.launch {
                        val id = container.repo.createPlaylist(name)
                        if (id >= 0) container.repo.addToPlaylist(id, video)
                        else snackbarHost.showSnackbar("Couldn't create playlist.")
                    }
                },
                onSelect = { playlist ->
                    saving = null
                    scope.launch {
                        container.repo.addToPlaylist(playlist.id, video)
                        snackbarHost.showSnackbar("Saved to ${playlist.name}")
                    }
                },
                close = { saving = null },
            )
        }

        // Flat editorial Snackbar
        if (!inPip) SnackbarHost(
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
