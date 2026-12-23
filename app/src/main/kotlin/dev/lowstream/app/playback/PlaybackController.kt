package dev.lowstream.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import dev.lowstream.app.data.db.LocalRepository
import dev.lowstream.app.data.extractor.SponsorBlockClient
import dev.lowstream.app.data.extractor.YouTubeExtractor
import dev.lowstream.app.data.prefs.PrefsStore
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.SponsorSegment
import dev.lowstream.app.model.StreamDetails
import dev.lowstream.app.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackUiState(
    val activeVideo: VideoItem? = null,
    val details: StreamDetails? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val selectedQuality: String = "1080p",
    val audioOnly: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val bitrateKbps: Int = 128,
    val chapters: List<Chapter> = emptyList(),
    val activeChapterIndex: Int = -1,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val queue: List<VideoItem> = emptyList(),
    val error: String? = null,
    val isOfflineFile: Boolean = false,
    val captionsEnabled: Boolean = false,
    val lastSkipNotice: String? = null,
)

class PlaybackController(
    private val context: Context,
    private val extractor: YouTubeExtractor,
    private val sponsorBlock: SponsorBlockClient,
    private val repo: LocalRepository,
    private val prefs: PrefsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var loadJob: Job? = null
    private var lastSkippedStartMs: Long = -1L
    private var lastHistoryWriteMs: Long = 0L

    private val _state = MutableStateFlow(
        PlaybackUiState(
            selectedQuality = prefs.state.value.defaultQuality,
            audioOnly = prefs.state.value.audioOnly,
            playbackSpeed = prefs.state.value.playbackSpeed,
        ),
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    val mediaController: Player? get() = controller

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.value = _state.value.copy(
                isBuffering = playbackState == Player.STATE_BUFFERING,
            )
            if (playbackState == Player.STATE_ENDED) {
                playNextInQueue()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                isLoading = false,
                error = error.message ?: "Playback failed",
            )
        }
    }

    suspend fun ensureController(): MediaController {
        controller?.let { return it }
        val token = SessionToken(context, ComponentName(context, PlayerService::class.java))
        val mc = MediaController.Builder(context, token).buildAsync().await()
        mc.addListener(playerListener)
        mc.setPlaybackSpeed(_state.value.playbackSpeed)
        controller = mc
        startTicker()
        return mc
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && _state.value.activeVideo != null) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0L }
                        ?: ((_state.value.activeVideo?.durationSec ?: 0L) * 1000L)
                    val chapters = _state.value.chapters
                    val activeIdx = chapters.indexOfLast { it.startMs <= pos }

                    // SponsorBlock auto-skip
                    var skipNotice = _state.value.lastSkipNotice
                    if (prefs.state.value.sponsorBlockEnabled && mc.isPlaying) {
                        val hit = _state.value.sponsorSegments.firstOrNull {
                            pos >= it.startMs && pos < it.endMs - 600L && it.startMs != lastSkippedStartMs
                        }
                        if (hit != null) {
                            lastSkippedStartMs = hit.startMs
                            mc.seekTo(hit.endMs)
                            skipNotice = "Skipped ${hit.category}"
                        }
                    }

                    _state.value = _state.value.copy(
                        positionMs = pos,
                        durationMs = dur,
                        activeChapterIndex = activeIdx,
                        isPlaying = mc.isPlaying,
                        lastSkipNotice = skipNotice,
                    )

                    // Persist history every 5 seconds while playing
                    val now = System.currentTimeMillis()
                    val v = _state.value.activeVideo
                    if (v != null && mc.isPlaying && now - lastHistoryWriteMs > 5_000L) {
                        lastHistoryWriteMs = now
                        scope.launch { repo.recordHistory(v, pos, dur) }
                    }
                }
                delay(400L)
            }
        }
    }

    fun play(
        video: VideoItem,
        startMs: Long = video.lastPositionMs,
        forceAudioOnly: Boolean? = null,
        enqueueRelated: Boolean = true,
    ) {
        loadJob?.cancel()
        lastSkippedStartMs = -1L
        val targetAudioOnly = forceAudioOnly ?: prefs.state.value.audioOnly
        val targetQuality = prefs.state.value.defaultQuality

        _state.value = _state.value.copy(
            activeVideo = video,
            isLoading = true,
            error = null,
            audioOnly = targetAudioOnly,
            selectedQuality = targetQuality,
            positionMs = startMs,
            durationMs = video.durationSec * 1000L,
            chapters = emptyList(),
            sponsorSegments = emptyList(),
            isOfflineFile = false,
            lastSkipNotice = null,
        )

        loadJob = scope.launch {
            val mc = runCatching { ensureController() }.getOrElse { e ->
                _state.value = _state.value.copy(isLoading = false, error = "Player unavailable: ${e.message}")
                return@launch
            }

            // 1) Offline-first: check if downloaded locally
            val localPath = repo.getDownloadedFilePath(video.id)
            if (localPath != null) {
                val item = buildMediaItem(Uri.fromFile(File(localPath)), video)
                mc.setMediaItem(item, startMs)
                mc.setPlaybackSpeed(_state.value.playbackSpeed)
                mc.prepare()
                mc.playWhenReady = true
                _state.value = _state.value.copy(
                    isLoading = false,
                    isOfflineFile = true,
                )
                repo.recordHistory(video, startMs, video.durationSec * 1000L)
                return@launch
            }

            // 2) Live extraction via NewPipeExtractor
            val details = runCatching { extractor.getStreamDetails(video.url) }.getOrElse { e ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = e.message ?: "Could not load stream",
                )
                return@launch
            }

            val updatedQueue = if (enqueueRelated && _state.value.queue.none { it.id == details.video.id }) {
                listOf(details.video) + details.relatedVideos.take(10)
            } else {
                _state.value.queue
            }

            _state.value = _state.value.copy(
                activeVideo = details.video,
                details = details,
                chapters = details.chapters,
                queue = updatedQueue,
                bitrateKbps = details.audioOptions.firstOrNull()?.bitrateKbps ?: 128,
            )

            applyStream(mc, details, targetQuality, targetAudioOnly, startMs)
            repo.recordHistory(details.video, startMs, details.video.durationSec * 1000L)

            // Fetch SponsorBlock segments asynchronously
            if (prefs.state.value.sponsorBlockEnabled) {
                launch {
                    val segs = sponsorBlock.fetchSegments(details.video.id)
                    _state.value = _state.value.copy(sponsorSegments = segs)
                }
            }
        }
    }

    private suspend fun applyStream(
        mc: MediaController,
        details: StreamDetails,
        quality: String,
        audioOnly: Boolean,
        startMs: Long,
    ) {
        val targetHeight = quality.filter { it.isDigit() }.toIntOrNull() ?: 1080
        if (audioOnly) {
            val bestAudio = details.audioOptions.firstOrNull()
            if (bestAudio == null) {
                _state.value = _state.value.copy(isLoading = false, error = "No audio stream found")
                return
            }
            mc.setMediaItem(buildMediaItem(Uri.parse(bestAudio.url), details.video), startMs)
            mc.setPlaybackSpeed(_state.value.playbackSpeed)
            mc.prepare()
            mc.playWhenReady = true
            _state.value = _state.value.copy(
                isLoading = false,
                audioOnly = true,
                bitrateKbps = bestAudio.bitrateKbps,
            )
            return
        }

        // Prefer matching muxed stream; otherwise merge best video-only + best audio
        val muxed = details.videoOptions.filter { !it.isVideoOnly }
        val videoOnly = details.videoOptions.filter { it.isVideoOnly }

        val bestExactMuxed = muxed.filter { it.height <= targetHeight }.maxByOrNull { it.height }
        val bestVideoOnly = videoOnly.filter { it.height <= targetHeight }.maxByOrNull { it.height }
        val bestAudio = details.audioOptions.firstOrNull()

        if (bestVideoOnly != null && bestAudio != null && (bestExactMuxed == null || bestVideoOnly.height > bestExactMuxed.height)) {
            val bundle = Bundle().apply {
                putString(PlayerService.KEY_VIDEO_URL, bestVideoOnly.url)
                putString(PlayerService.KEY_AUDIO_URL, bestAudio.url)
                putLong(PlayerService.KEY_START_MS, startMs)
                putString(PlayerService.KEY_TITLE, details.video.title)
                putString(PlayerService.KEY_ARTIST, details.video.channelName)
                putString(PlayerService.KEY_ARTWORK, details.video.thumbnailUrl)
            }
            mc.sendCustomCommand(SessionCommand(PlayerService.CMD_SET_MERGED_SOURCE, Bundle.EMPTY), bundle).await()
            mc.setPlaybackSpeed(_state.value.playbackSpeed)
            _state.value = _state.value.copy(
                isLoading = false,
                selectedQuality = bestVideoOnly.label,
                audioOnly = false,
                bitrateKbps = bestAudio.bitrateKbps,
            )
        } else {
            val chosenUrl = bestExactMuxed?.url
                ?: details.hlsUrl
                ?: muxed.firstOrNull()?.url
                ?: bestAudio?.url
            if (chosenUrl == null) {
                _state.value = _state.value.copy(isLoading = false, error = "No playable stream found")
                return
            }
            mc.setMediaItem(buildMediaItem(Uri.parse(chosenUrl), details.video), startMs)
            mc.setPlaybackSpeed(_state.value.playbackSpeed)
            mc.prepare()
            mc.playWhenReady = true
            _state.value = _state.value.copy(
                isLoading = false,
                selectedQuality = bestExactMuxed?.label ?: quality,
                audioOnly = false,
            )
        }
    }

    private fun buildMediaItem(uri: Uri, video: VideoItem): MediaItem =
        MediaItem.Builder()
            .setUri(uri)
            .setMediaId(video.id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .setArtist(video.channelName)
                    .apply {
                        if (video.thumbnailUrl.isNotBlank()) setArtworkUri(Uri.parse(video.thumbnailUrl))
                    }
                    .build(),
            )
            .build()

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms.coerceAtLeast(0L))
        _state.value = _state.value.copy(positionMs = ms.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val target = (_state.value.positionMs + deltaMs).coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        seekTo(target)
    }

    fun setSpeed(speed: Float) {
        prefs.setPlaybackSpeed(speed)
        controller?.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(playbackSpeed = speed)
    }

    fun cycleSpeed() {
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val cur = speeds.indexOfFirst { kotlin.math.abs(it - _state.value.playbackSpeed) < 0.05f }
        setSpeed(speeds[(cur + 1) % speeds.size])
    }

    fun setQuality(quality: String) {
        if (quality == "Audio Only") {
            setAudioOnly(true)
            return
        }
        prefs.setDefaultQuality(quality)
        _state.value = _state.value.copy(selectedQuality = quality, audioOnly = false)
        val details = _state.value.details ?: return
        val mc = controller ?: return
        val pos = mc.currentPosition.coerceAtLeast(0L)
        scope.launch { applyStream(mc, details, quality, audioOnly = false, startMs = pos) }
    }

    fun setAudioOnly(audioOnly: Boolean) {
        prefs.setAudioOnly(audioOnly)
        _state.value = _state.value.copy(audioOnly = audioOnly)
        val details = _state.value.details ?: return
        val mc = controller ?: return
        val pos = mc.currentPosition.coerceAtLeast(0L)
        scope.launch { applyStream(mc, details, _state.value.selectedQuality, audioOnly, startMs = pos) }
    }

    fun toggleCaptions() {
        _state.value = _state.value.copy(captionsEnabled = !_state.value.captionsEnabled)
    }

    fun clearSkipNotice() {
        _state.value = _state.value.copy(lastSkipNotice = null)
    }

    fun stopAndDismiss() {
        controller?.stop()
        controller?.clearMediaItems()
        _state.value = PlaybackUiState(
            selectedQuality = prefs.state.value.defaultQuality,
            audioOnly = prefs.state.value.audioOnly,
            playbackSpeed = prefs.state.value.playbackSpeed,
        )
    }

    fun addToQueue(video: VideoItem) {
        val q = _state.value.queue.toMutableList()
        if (q.none { it.id == video.id }) {
            q.add(video)
            _state.value = _state.value.copy(queue = q)
        }
    }

    fun removeFromQueue(videoId: String) {
        _state.value = _state.value.copy(queue = _state.value.queue.filterNot { it.id == videoId })
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val q = _state.value.queue.toMutableList()
        if (fromIndex !in q.indices || toIndex !in q.indices || fromIndex == toIndex) return
        val item = q.removeAt(fromIndex)
        q.add(toIndex, item)
        _state.value = _state.value.copy(queue = q)
    }

    fun playNextInQueue() {
        val q = _state.value.queue
        val curId = _state.value.activeVideo?.id
        val idx = q.indexOfFirst { it.id == curId }
        val next = q.getOrNull(idx + 1) ?: return
        play(next, startMs = 0L, enqueueRelated = false)
    }

    fun playPreviousInQueue() {
        if (_state.value.positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        val q = _state.value.queue
        val curId = _state.value.activeVideo?.id
        val idx = q.indexOfFirst { it.id == curId }
        val prev = q.getOrNull(idx - 1) ?: return
        play(prev, startMs = 0L, enqueueRelated = false)
    }

    fun onAppBackgrounded() {
        if (!prefs.state.value.backgroundAudio && controller?.isPlaying == true) {
            controller?.pause()
        }
    }
}
