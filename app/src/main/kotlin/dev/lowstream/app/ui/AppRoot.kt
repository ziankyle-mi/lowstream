package dev.lowstream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lowstream.app.AppContainer
import dev.lowstream.app.data.extractor.Results
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.DeepLink
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.MainTab
import dev.lowstream.app.model.PlaylistSummary
import dev.lowstream.app.model.SearchFilter
import dev.lowstream.app.model.TasteProfile
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.playback.PlaybackProgress
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.components.EditorialBottomBar
import dev.lowstream.app.ui.components.LaunchSplash
import dev.lowstream.app.ui.components.MiniPlayer
import dev.lowstream.app.ui.components.SideNav
import dev.lowstream.app.ui.components.TopMasthead
import dev.lowstream.app.ui.feed.FeedCategories
import dev.lowstream.app.ui.feed.FeedScreen
import dev.lowstream.app.ui.feed.FeedTabFollowing
import dev.lowstream.app.ui.feed.FeedTabTop
import dev.lowstream.app.ui.player.PlayerHost
import dev.lowstream.app.ui.saved.SaveSheet
import dev.lowstream.app.ui.saved.SavedScreen
import dev.lowstream.app.ui.search.SearchScreen
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    externalLink: DeepLink? = null,
    onExternalLinkConsumed: () -> Unit = {},
) {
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
    val notInterested by container.repo.notInterested.collectAsStateWithLifecycle()
    val notInterestedIds = remember(notInterested) { notInterested.map { it.videoId }.toSet() }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.FEED) }
    val pagerState = rememberPagerState(initialPage = selectedTab.ordinal, pageCount = { MainTab.entries.size })
    val subStack = remember { mutableStateListOf<SubRoute>() }
    val tabStates = rememberSaveableStateHolder()

    fun selectMainTab(tab: MainTab) {
        selectedTab = tab
        scope.launch {
            if (pagerState.currentPage != tab.ordinal) {
                pagerState.animateScrollToPage(tab.ordinal, animationSpec = tween(220, easing = LowEase))
            }
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        val pageTab = MainTab.entries.getOrNull(pagerState.currentPage) ?: MainTab.FEED
        if (selectedTab != pageTab) selectedTab = pageTab
    }

    var overlay by remember { mutableStateOf(PlayerOverlay.COLLAPSED) }
    var saving by remember { mutableStateOf<VideoItem?>(null) }
    var actionVideo by remember { mutableStateOf<VideoItem?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showSplash by rememberSaveable { mutableStateOf(externalLink == null) }

    var feedCategory by rememberSaveable { mutableStateOf(FeedCategories.first()) }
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

    val tasteProfile = remember(history, watchLater, subs, bookmarks, notInterested) {
        TasteProfile.build(history, watchLater, subs, bookmarks, notInterested)
    }

    fun loadFeed(category: String, forceRefresh: Boolean = false) {
        val picked = category.takeIf { it in FeedCategories } ?: FeedTabTop
        feedCategory = picked
        feed.load {
            val items = when (picked) {
                FeedTabTop -> {
                    val profile = TasteProfile.build(
                        container.repo.history.value,
                        container.repo.watchLater.value,
                        container.repo.subscriptions.value,
                        container.repo.bookmarks.value,
                        container.repo.notInterested.value,
                    )
                    container.extractor.recommendedFeed(profile)
                }
                FeedTabFollowing -> {
                    container.extractor.followingFeed(
                        container.repo.subscriptions.value,
                        forceRefresh = forceRefresh,
                    )
                }
                else -> container.extractor.feedForCategory(picked)
            }
            val dismissed = container.repo.notInterested.value.map { it.videoId }.toSet()
            val visible = items.filterNot { it.id in dismissed }
            visible.take(3).forEach { v -> container.extractor.prefetchStream(v.url) }
            Results(visible)
        }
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

    fun playVideo(
        v: VideoItem,
        startMs: Long = history.firstOrNull { it.id == v.id }?.lastPositionMs ?: v.lastPositionMs,
        audioOnly: Boolean = false,
    ) {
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
        } else {
            scope.launch { snackbarHost.showSnackbar("Already in Up Next") }
        }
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
            val nowFollowing = container.repo.toggleSubscription(channel)
            if (feedCategory == FeedTabFollowing) {
                loadFeed(FeedTabFollowing)
            }
            snackbarHost.currentSnackbarData?.dismiss()
            if (nowFollowing) {
                snackbarHost.showSnackbar(
                    "Following ${channel.name}",
                    duration = SnackbarDuration.Short,
                )
            } else {
                val choice = snackbarHost.showSnackbar(
                    "Unfollowed ${channel.name}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
                if (choice == SnackbarResult.ActionPerformed && !container.repo.isSubscribed(channel.url)) {
                    container.repo.toggleSubscription(channel)
                    if (feedCategory == FeedTabFollowing) loadFeed(FeedTabFollowing)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        container.playback.warmUp()
        container.repo.awaitReady()
        loadFeed(feedCategory)
        if (submitted.isNotEmpty()) runSearch()
    }
    LaunchedEffect(openPlayer) {
        if (openPlayer) {
            if (playback.activeVideo != null) {
                overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
            }
            onPlayerOpened()
        }
    }
    LaunchedEffect(subStack.lastOrNull()) {
        if (subStack.lastOrNull() == SubRoute.Settings) {
            cacheBytes = withContext(Dispatchers.IO) { container.repo.cacheSizeBytes() }
        }
    }

    LaunchedEffect(externalLink) {
        val link = externalLink ?: return@LaunchedEffect
        when (link) {
            is DeepLink.Video -> {
                val stub = VideoItem(
                    id = link.videoId,
                    url = link.url,
                    title = "Loading video…",
                    channelName = "",
                    channelUrl = "",
                )
                playVideo(stub, startMs = link.startMs)
            }
            is DeepLink.Channel -> {
                overlay = PlayerOverlay.COLLAPSED
                subStack.add(
                    SubRoute.Channel(
                        ChannelItem(
                            id = link.url.hashCode().toUInt().toString(16),
                            url = link.url,
                            name = link.displayHint,
                        ),
                    ),
                )
            }
            is DeepLink.Playlist -> {
                overlay = PlayerOverlay.COLLAPSED
                subStack.add(
                    SubRoute.PublicPlaylist(
                        PlaylistSummary(
                            id = link.playlistId,
                            url = link.url,
                            name = "Playlist",
                        ),
                    ),
                )
            }
        }
        onExternalLinkConsumed()
    }

    LaunchedEffect(playback.lastSkipNotice) {
        val msg = playback.lastSkipNotice ?: return@LaunchedEffect
        snackbarHost.showSnackbar(msg, duration = SnackbarDuration.Short)
        container.playback.clearSkipNotice()
    }

    SystemBarsEffect(isFullscreen = isFullscreen, isDark = colors.isDark)

    BackHandler(enabled = isFullscreen || overlay != PlayerOverlay.COLLAPSED || subStack.isNotEmpty() || selectedTab != MainTab.FEED) {
        when {
            overlay == PlayerOverlay.QUEUE -> overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO
            isFullscreen -> isFullscreen = false
            overlay == PlayerOverlay.AUDIO -> backToVideo()
            overlay == PlayerOverlay.VIDEO -> overlay = PlayerOverlay.COLLAPSED
            subStack.isNotEmpty() -> subStack.removeAt(subStack.lastIndex)
            selectedTab != MainTab.FEED -> selectMainTab(MainTab.FEED)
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

        val browseContent: @Composable (Modifier) -> Unit = { mod ->
            Row(modifier = mod) {
                if (useRail && subStack.isEmpty()) SideNav(selectedTab, ::selectMainTab)
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f)) {
                        val topSub = subStack.lastOrNull()
                        if (topSub != null) {
                            SubRouteHost(
                                route = topSub,
                                container = container,
                                scope = scope,
                                snackbarHost = snackbarHost,
                                prefs = prefs,
                                subs = subs,
                                historyCount = history.size,
                                notInterestedCount = notInterested.size,
                                watchLater = watchLater,
                                playlists = playlists,
                                bookmarks = bookmarks,
                                downloads = downloads,
                                storagePair = storagePair,
                                cacheBytes = cacheBytes,
                                onCacheBytesUpdated = { cacheBytes = it },
                                onPop = { subStack.removeAt(subStack.lastIndex) },
                                onPush = { subStack.add(it) },
                                onOpenSearch = {
                                    subStack.clear()
                                    selectMainTab(MainTab.SEARCH)
                                },
                                onPlayVideo = ::playVideo,
                                onQueue = ::queue,
                                onMore = { actionVideo = it },
                                onToggleSubscription = ::toggleSubscription,
                                onHistoryCleared = {
                                    if (feedCategory == FeedCategories.first()) loadFeed(feedCategory)
                                },
                                onNotInterestedCleared = {
                                    if (feedCategory == FeedCategories.first()) loadFeed(feedCategory)
                                },
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                TopMasthead(
                                    onHomeClick = { selectMainTab(MainTab.FEED) },
                                    onOpenSubscriptions = { subStack.add(SubRoute.Subscriptions) },
                                    onOpenSettings = { subStack.add(SubRoute.Settings) },
                                )
                                HorizontalPager(
                                    state = pagerState,
                                    beyondViewportPageCount = 1,
                                    modifier = Modifier.weight(1f),
                                ) { page ->
                                    val tab = MainTab.entries[page]
                                    tabStates.SaveableStateProvider(tab) {
                                        when (tab) {
                                            MainTab.FEED -> FeedScreen(
                                                selectedCategory = feedCategory,
                                                videos = remember(feed.results.videos, notInterestedIds) {
                                                    feed.results.videos.filterNot { it.id in notInterestedIds }
                                                },
                                                continueWatching = if (feedCategory == FeedTabTop) remember(history, notInterestedIds) {
                                                    history.filter { it.watchedProgress in 0.03f..0.92f && it.id !in notInterestedIds }.take(8)
                                                } else emptyList(),
                                                followedChannels = subs,
                                                tunedTopics = if (feedCategory == FeedTabTop) {
                                                    tasteProfile.summaryLabels(3)
                                                } else emptyList(),
                                                isLoading = feed.loading,
                                                error = if (feed.failed) "Check your connection and try again." else null,
                                                isOnline = isOnline,
                                                onSelectCategory = { loadFeed(it) },
                                                onQueue = ::queue,
                                                onMore = { actionVideo = it },
                                                onOpenDownloads = { subStack.add(SubRoute.Downloads) },
                                                onOpenChannel = ::openChannel,
                                                onOpenSearch = { selectMainTab(MainTab.SEARCH) },
                                                onVideoClick = { playVideo(it) },
                                                onRetry = { loadFeed(feedCategory, forceRefresh = true) },
                                            )
                                            MainTab.SEARCH -> SearchScreen(
                                                query = searchQuery,
                                                filter = searchFilter,
                                                state = search,
                                                followedUrls = remember(subs) { subs.map { it.url }.toSet() },
                                                onQueue = ::queue,
                                                onMore = { actionVideo = it },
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
                                                onToggleFollow = ::toggleSubscription,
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
                    }

                    if (playback.activeVideo != null && overlay == PlayerOverlay.COLLAPSED) {
                        MiniPlayerDock(
                            playback = playback,
                            progressFlow = container.playback.progress,
                            onOpen = { overlay = if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO },
                            onTogglePlay = container.playback::togglePlayPause,
                            onClose = container.playback::stopAndDismiss,
                        )
                    }

                    if (!useRail && subStack.isEmpty()) {
                        EditorialBottomBar(
                            selectedTab = selectedTab,
                            pageFractionProvider = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                            onSelect = ::selectMainTab,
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
                onQueue = ::queue,
                onMore = { actionVideo = it },
                openChannel = ::openChannel,
                toggleSubscription = ::toggleSubscription,
                onDownloads = {
                    if (subStack.lastOrNull() != SubRoute.Downloads) subStack.add(SubRoute.Downloads)
                },
                onSave = { saving = it },
            )
        }

        if (isWide && playback.activeVideo != null) {
            Row(modifier = Modifier.fillMaxSize()) {
                browseContent(Modifier.weight(1f).fillMaxHeight())
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.rule))
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    playerContent()
                }
            }
        } else if (playback.activeVideo != null && (full || overlay != PlayerOverlay.COLLAPSED)) {
            playerContent()
        } else {
            browseContent(Modifier.fillMaxSize())
        }

        actionVideo?.let { video ->
            if (!inPip) VideoActionSheet(
                video = video,
                inQueue = playback.queue.any { it.id == video.id },
                inWatchLater = watchLater.any { it.id == video.id },
                isFollowing = video.channelUrl.isNotBlank() && subs.any { it.url == video.channelUrl },
                onAddToQueue = { queue(video) },
                onToggleWatchLater = {
                    scope.launch {
                        val added = container.repo.toggleWatchLater(video)
                        snackbarHost.showSnackbar(
                            if (added) "Saved to Watch Later" else "Removed from Watch Later",
                            duration = SnackbarDuration.Short,
                        )
                    }
                },
                onSaveToPlaylist = { saving = video },
                onNotInterested = {
                    scope.launch {
                        container.repo.markNotInterested(video)
                        if (playback.activeVideo?.id != video.id) {
                            container.playback.removeFromQueue(video.id)
                        }
                        snackbarHost.currentSnackbarData?.dismiss()
                        val res = snackbarHost.showSnackbar(
                            "Won’t recommend this again",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            container.repo.restoreNotInterested(video.id)
                        }
                    }
                },
                onToggleFollow = ::toggleSubscription,
                onOpenChannel = { ch ->
                    overlay = PlayerOverlay.COLLAPSED
                    openChannel(ch)
                },
                onDismiss = { actionVideo = null },
            )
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
                        else snackbarHost.showSnackbar("Couldn’t create playlist.")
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

        if (!inPip) SnackbarHost(
            hostState = snackbarHost,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = when {
                        playback.activeVideo != null && overlay == PlayerOverlay.COLLAPSED && !useRail && subStack.isEmpty() -> 146.dp
                        playback.activeVideo != null && overlay == PlayerOverlay.COLLAPSED -> 84.dp
                        !useRail && subStack.isEmpty() -> 72.dp
                        else -> 18.dp
                    },
                    start = 20.dp,
                    end = 20.dp,
                ),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = colors.ink,
                contentColor = colors.surface,
                actionColor = colors.surface,
                shape = RoundedCornerShape(10.dp),
            )
        }

        if (showSplash && !inPip) {
            LaunchSplash(
                isFeedReady = feed.results.videos.isNotEmpty() || feed.failed,
                onFinished = { showSplash = false },
            )
        }
    }
}

/** Isolates tick-rate progress reads from AppRoot so browse screens stay still during playback. */
@Composable
private fun MiniPlayerDock(
    playback: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
) {
    val progress by progressFlow.collectAsStateWithLifecycle()
    val video = playback.activeVideo ?: return
    val fraction = if (progress.durationMs > 0L) progress.positionMs.toFloat() / progress.durationMs.toFloat() else 0f
    MiniPlayer(
        video = video,
        isPlaying = playback.isPlaying,
        progress = fraction,
        onOpen = onOpen,
        onTogglePlay = onTogglePlay,
        onClose = onClose,
    )
}
