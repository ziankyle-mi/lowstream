package dev.lowstream.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lowstream.app.AppContainer
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.audioTracks
import dev.lowstream.app.model.downloadSource
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.PlayerOverlay
import kotlinx.coroutines.launch

@Composable
fun PlayerHost(
    container: AppContainer,
    playback: PlaybackUiState,
    overlay: PlayerOverlay,
    onOverlay: (PlayerOverlay) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    inPip: Boolean,
    isOnline: Boolean,
    onRequestNotificationPermission: () -> Unit,
    backToVideo: () -> Unit,
    playVideo: (VideoItem, Long, Boolean) -> Unit,
    onQueue: (VideoItem) -> Unit,
    onMore: (VideoItem) -> Unit,
    openChannel: (ChannelItem) -> Unit,
    toggleSubscription: (ChannelItem) -> Unit,
    onDownloads: () -> Unit,
    onSave: (VideoItem) -> Unit,
) {
    val active = playback.activeVideo ?: return
    val scope = rememberCoroutineScope()
    val prefs by container.prefs.state.collectAsStateWithLifecycle()
    val subs by container.repo.subscriptions.collectAsStateWithLifecycle()
    val watchLater by container.repo.watchLater.collectAsStateWithLifecycle()
    val downloads by container.repo.downloads.collectAsStateWithLifecycle()
    val notInterested by container.repo.notInterested.collectAsStateWithLifecycle()
    val notInterestedIds = remember(notInterested) { notInterested.map { it.videoId }.toSet() }
    val isSub = subs.any { it.url == active.channelUrl }
    val channel = ChannelItem(
        id = active.channelUrl.hashCode().toUInt().toString(16),
        url = active.channelUrl, name = active.channelName, avatarUrl = active.channelAvatarUrl,
    )
    val isSaved = watchLater.any { it.id == active.id }
    val download = downloads.firstOrNull { it.video.id == active.id }
    val downloadLabel = remember(download, playback.details, playback.audioOnly, prefs.defaultQuality) {
        when (download?.status) {
            DownloadStatus.COMPLETED -> if (download.isAudioOnly && !playback.audioOnly) "Audio saved" else "Offline"
            DownloadStatus.DOWNLOADING -> if (download.progress > 0f) "${(download.progress * 100).toInt()}%" else "Starting…"
            DownloadStatus.QUEUED -> "Queued"
            DownloadStatus.FAILED -> if (download.isAudioOnly) "Retry audio" else "Retry video"
            null -> if (playback.details?.downloadSource(playback.audioOnly, prefs.defaultQuality) != null)
                "Download" else null
        }
    }
    fun downloadAction() {
        if (download != null && download.status != DownloadStatus.FAILED) {
            onOverlay(PlayerOverlay.COLLAPSED)
            onDownloads()
        } else {
            onRequestNotificationPermission()
            container.startDownload(active, download?.isAudioOnly ?: playback.audioOnly)
        }
    }
    when (if (inPip) PlayerOverlay.VIDEO else overlay) {
        PlayerOverlay.AUDIO -> {
            val progress by container.playback.progress.collectAsStateWithLifecycle()
            AudioPlayerScreen(
                playback = playback,
                progress = progress,
                onCollapse = backToVideo,
                canReturnToVideo = !playback.audioFile || isOnline,
                downloadLabel = downloadLabel,
                onDownload = ::downloadAction,
                onRetry = {
                    container.playback.play(active, progress.positionMs, forceAudioOnly = true, forceRefresh = true)
                },
                onOpenQueue = { onOverlay(PlayerOverlay.QUEUE) },
                onTogglePlay = container.playback::togglePlayPause,
                onSeek = container.playback::seekTo,
                onSkipBack10 = { container.playback.seekBy(-10_000L) },
                onSkipForward10 = { container.playback.seekBy(10_000L) },
                onPrev = container.playback::playPreviousInQueue,
                onNext = container.playback::playNextInQueue,
                onBookmark = {
                    scope.launch {
                        container.repo.addBookmark(active, progress.positionMs)
                    }
                },
            )
        }
        PlayerOverlay.QUEUE -> {
            val progress by container.playback.progress.collectAsStateWithLifecycle()
            UpNextScreen(
                playback = playback,
                progress = progress,
                onClose = { onOverlay(if (playback.audioOnly) PlayerOverlay.AUDIO else PlayerOverlay.VIDEO) },
                onPlayItem = { playVideo(it, 0L, playback.audioOnly) },
                onMoveUp = { idx -> container.playback.moveQueueItem(idx, idx - 1) },
                onMoveDown = { idx -> container.playback.moveQueueItem(idx, idx + 1) },
                onRemove = container.playback::removeFromQueue,
            )
        }
        else -> PlayerScreen(
            playback = playback,
            progressFlow = container.playback.progress,
            player = container.playback.mediaController,
            prefs = prefs,
            isSubscribed = isSub,
            isSaved = isSaved,
            downloadLabel = downloadLabel,
            inPip = inPip,
            isFullscreen = isFullscreen,
            onCollapse = {
                if (isFullscreen) onToggleFullscreen()
                onOverlay(PlayerOverlay.COLLAPSED)
            },
            onToggleFullscreen = onToggleFullscreen,
            onTogglePlay = container.playback::togglePlayPause,
            onSeek = container.playback::seekTo,
            onSeekBy = container.playback::seekBy,
            onChapterClick = container.playback::seekTo,
            onChannelClick = {
                if (channel.url.isNotBlank()) {
                    onOverlay(PlayerOverlay.COLLAPSED)
                    openChannel(channel)
                }
            },
            onToggleSubscribe = { if (channel.url.isNotBlank()) toggleSubscription(channel) },
            onOpenAudioPlayer = {
                container.playback.setAudioOnly(true)
                onOverlay(PlayerOverlay.AUDIO)
            },
            onCaption = container.playback::setCaption,
            audioTracks = playback.details?.audioOptions?.audioTracks().orEmpty(),
            onAudioTrack = container.playback::setAudioTrack,
            onOpenQueue = { onOverlay(PlayerOverlay.QUEUE) },
            onDownload = ::downloadAction,
            onToggleSave = { onSave(active) },
            onSelectSpeed = container.playback::setSpeed,
            onSelectQuality = container.playback::setQuality,
            onBackgroundAudioChange = container.prefs::setBackgroundAudio,
            onSponsorBlockChange = container.prefs::setSponsorBlockEnabled,
            onRetry = {
                val pos = container.playback.progress.value.positionMs
                container.playback.play(active, pos, forceAudioOnly = false, forceRefresh = true)
            },
            onLoadComments = { url -> container.extractor.getComments(url, active.channelUrl) },
            notInterestedIds = notInterestedIds,
            onPlayRelated = { playVideo(it, 0L, false) },
            onQueueRelated = onQueue,
            onMoreRelated = onMore,
        )
    }
}
