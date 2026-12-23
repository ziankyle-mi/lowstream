package dev.lowstream.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import dev.lowstream.app.data.db.LocalRepository
import dev.lowstream.app.data.extractor.SponsorBlockClient
import dev.lowstream.app.data.extractor.YouTubeExtractor
import dev.lowstream.app.data.prefs.PrefsStore
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.SponsorSegment
import dev.lowstream.app.model.StreamDetails
import dev.lowstream.app.model.SubtitleOption
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.atQuality
import dev.lowstream.app.model.playableVideos
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    val caption: SubtitleOption? = null,
    val audioFile: Boolean = false,
    val lastSkipNotice: String? = null,
)

internal fun mediaCaption(url: String, language: String, mimeType: String) =
    MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
        .setMimeType(mimeType)
        .setLanguage(language)
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
        .build()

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
    private var switchJob: Job? = null
    private var lastSkippedStartMs: Long = -1L
    private var lastHistoryWriteMs: Long = 0L

    private val _state = MutableStateFlow(
        PlaybackUiState(
            selectedQuality = prefs.state.value.defaultQuality,
            playbackSpeed = prefs.state.value.playbackSpeed,
        ),
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    val mediaController: Player? get() = controller

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying && _state.value.isPlaying) savePosition()
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.value = _state.value.copy(
                isBuffering = playbackState == Player.STATE_BUFFERING,
            )
            if (playbackState == Player.STATE_ENDED) {
                savePosition(finished = true)
                playNextInQueue()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                isLoading = false,
                isBuffering = false,
                error = "Couldn’t play this stream. Try again.",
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
                val current = _state.value
                if (mc != null && current.activeVideo != null && !current.isLoading &&
                    current.error == null && mc.currentMediaItem?.mediaId == current.activeVideo.id
                ) {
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

    private fun savePosition(finished: Boolean = false) {
        val mc = controller ?: return
        val video = _state.value.activeVideo ?: return
        if (mc.currentMediaItem?.mediaId != video.id || _state.value.isLoading) return
        val duration = mc.duration.takeIf { it > 0 } ?: video.durationSec * 1000
        val position = if (finished || mc.playbackState == Player.STATE_ENDED) 0L else mc.currentPosition.coerceAtLeast(0)
        scope.launch { repo.recordHistory(video, position, duration) }
    }

    fun play(
        video: VideoItem,
        startMs: Long = video.lastPositionMs,
        forceAudioOnly: Boolean = false,
        enqueueRelated: Boolean = true,
        resume: Boolean = true,
    ) {
        savePosition()
        loadJob?.cancel()
        switchJob?.cancel()
        controller?.pause()
        controller?.clearMediaItems()
        lastSkippedStartMs = -1L
        val targetAudioOnly = forceAudioOnly
        val targetQuality = prefs.state.value.defaultQuality

        _state.value = _state.value.copy(
            activeVideo = video,
            details = null,
            isPlaying = false,
            isBuffering = false,
            caption = null,
            audioFile = false,
            activeChapterIndex = -1,
            queue = if (enqueueRelated && _state.value.queue.none { it.id == video.id }) listOf(video) else _state.value.queue,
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
            try {
                val mc = ensureController()
                val local = repo.localDownload(video.id)
                if (local != null && (!local.isAudioOnly || targetAudioOnly)) {
                    val item = buildMediaItem(Uri.fromFile(File(local.localPath)), video)
                    mc.setMediaItem(item, startMs)
                    mc.prepare()
                    mc.playWhenReady = resume
                    _state.value = _state.value.copy(
                        isLoading = false, isOfflineFile = true, audioFile = local.isAudioOnly,
                        selectedQuality = local.qualityLabel,
                    )
                } else {
                    val details = extractor.getStreamDetails(video.url)
                    ensureActive()
                    val queue = _state.value.queue
                    _state.value = _state.value.copy(
                        activeVideo = details.video,
                        details = details,
                        chapters = details.chapters,
                        queue = if (enqueueRelated && queue.size <= 1) {
                            (listOf(details.video) + details.relatedVideos).distinctBy { it.id }.take(11)
                        } else queue,
                    )
                    applyStream(mc, details, targetQuality, targetAudioOnly, startMs, resume, null)
                    if (prefs.state.value.sponsorBlockEnabled) {
                        launch {
                            val segments = sponsorBlock.fetchSegments(details.video.id)
                            ensureActive()
                            _state.value = _state.value.copy(sponsorSegments = segments)
                        }
                    }
                }
                val active = _state.value.activeVideo ?: return@launch
                repo.recordHistory(active, startMs, active.durationSec * 1000)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false, isBuffering = false,
                    error = "Couldn't open this stream. Check your connection and retry.")
            }
        }
    }

    private suspend fun applyStream(
        mc: MediaController,
        details: StreamDetails,
        quality: String,
        audioOnly: Boolean,
        startMs: Long,
        resume: Boolean,
        caption: SubtitleOption?,
    ) {
        val audio = details.audioOptions.firstOrNull()
        val video = details.playableVideos().atQuality(quality)
        val source = if (audioOnly) audio?.url else video?.url ?: details.hlsUrl
        checkNotNull(source)
        val selected = caption.takeUnless { audioOnly }
        if (video?.isVideoOnly == true && !audioOnly) {
            val bundle = Bundle().apply {
                putString(PlayerService.KEY_VIDEO_URL, source)
                putString(PlayerService.KEY_AUDIO_URL, requireNotNull(audio).url)
                putLong(PlayerService.KEY_START_MS, startMs)
                putString(PlayerService.KEY_TITLE, details.video.title)
                putString(PlayerService.KEY_ARTIST, details.video.channelName)
                putString(PlayerService.KEY_ARTWORK, details.video.thumbnailUrl)
                putString("mediaId", details.video.id)
                putBoolean("resume", resume)
                putString("caption", selected?.url)
                putString("language", selected?.languageCode)
                putString("captionType", selected?.mimeType)
            }
            val result = mc.sendCustomCommand(SessionCommand(PlayerService.CMD_SET_MERGED_SOURCE, Bundle.EMPTY), bundle).await()
            check(result.resultCode == SessionResult.RESULT_SUCCESS)
        } else {
            val item = buildMediaItem(Uri.parse(source), details.video).buildUpon()
            if (selected != null) item.setSubtitleConfigurations(listOf(mediaCaption(selected.url, selected.languageCode, selected.mimeType)))
            if (!audioOnly && video == null) item.setMimeType(MimeTypes.APPLICATION_M3U8)
            mc.setMediaItem(item.build(), startMs)
            mc.prepare()
            mc.playWhenReady = resume
        }
        mc.setPlaybackSpeed(_state.value.playbackSpeed)
        _state.value = _state.value.copy(
            isLoading = false, selectedQuality = video?.label ?: "Auto",
            audioOnly = audioOnly, bitrateKbps = audio?.bitrateKbps ?: 0, caption = selected,
        )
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
        if (mc.playbackState == Player.STATE_ENDED) {
            mc.seekTo(0)
            mc.play()
        } else if (mc.playWhenReady) mc.pause() else mc.play()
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

    fun setQuality(quality: String) {
        prefs.setDefaultQuality(quality)
        switchSource(quality = quality)
    }

    fun setAudioOnly(audioOnly: Boolean) {
        val state = _state.value
        if ((state.audioFile && !audioOnly) || (!state.isOfflineFile && state.details == null)) {
            val resume = state.isLoading || controller?.playWhenReady == true
            state.activeVideo?.let { play(it, state.positionMs, audioOnly, resume = resume) }
            return
        }
        if (state.isOfflineFile) {
            _state.value = state.copy(audioOnly = audioOnly)
        } else {
            switchSource(audioOnly = audioOnly)
        }
    }

    fun setCaption(caption: SubtitleOption?) = switchSource(caption = caption)

    private fun switchSource(
        quality: String = _state.value.selectedQuality,
        audioOnly: Boolean = _state.value.audioOnly,
        caption: SubtitleOption? = _state.value.caption,
    ) {
        val mc = controller ?: return
        val state = _state.value
        val details = state.details ?: return
        val pos = mc.currentPosition.coerceAtLeast(0)
        val resume = mc.playWhenReady
        switchJob?.cancel()
        _state.value = state.copy(isLoading = true, audioOnly = audioOnly, error = null)
        switchJob = scope.launch {
            try {
                applyStream(mc, details, quality, audioOnly, pos, resume, caption)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(isLoading = false, error = "Stream unavailable. Try another quality.")
            }
        }
    }

    fun clearSkipNotice() {
        _state.value = _state.value.copy(lastSkipNotice = null)
    }

    fun stopAndDismiss() {
        savePosition()
        loadJob?.cancel()
        switchJob?.cancel()
        tickerJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.stop()
        controller?.clearMediaItems()
        controller?.release()
        controller = null
        _state.value = PlaybackUiState(
            selectedQuality = prefs.state.value.defaultQuality,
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
        play(next, 0L, _state.value.audioOnly, enqueueRelated = false)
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
        play(prev, 0L, _state.value.audioOnly, enqueueRelated = false)
    }

    fun onAppBackgrounded() {
        savePosition()
        if (!prefs.state.value.backgroundAudio && controller?.isPlaying == true) {
            controller?.pause()
        }
    }
}
