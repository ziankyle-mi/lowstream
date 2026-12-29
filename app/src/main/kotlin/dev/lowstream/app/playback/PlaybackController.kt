package dev.lowstream.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Immutable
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
import dev.lowstream.app.model.AudioOption
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.SponsorSegment
import dev.lowstream.app.model.StreamAttempt
import dev.lowstream.app.model.StreamDetails
import dev.lowstream.app.model.SubtitleOption
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.audioTracks
import dev.lowstream.app.model.classifyPlaybackError
import dev.lowstream.app.model.originalAudioLanguage
import dev.lowstream.app.model.playbackAttempts
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Continuous playback readouts, kept separate so browse screens never recompose on ticks. */
@Immutable
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeChapterIndex: Int = -1,
)

@Immutable
data class PlaybackUiState(
    val activeVideo: VideoItem? = null,
    val details: StreamDetails? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasRenderedFirstFrame: Boolean = false,
    val selectedQuality: String = "1080p",
    val audioOnly: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val bitrateKbps: Int = 128,
    val chapters: List<Chapter> = emptyList(),
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val queue: List<VideoItem> = emptyList(),
    val errorTitle: String? = null,
    val error: String? = null,
    val canRetry: Boolean = true,
    val isOfflineFile: Boolean = false,
    val caption: SubtitleOption? = null,
    val audioTrack: AudioOption? = null,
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
    private val isOnlineProvider: () -> Boolean = { true },
    private val isMeteredProvider: () -> Boolean = { false },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var loadJob: Job? = null
    private var switchJob: Job? = null
    private var fallbackJob: Job? = null
    private var lastSkippedStartMs: Long = -1L
    private var lastHistoryWriteMs: Long = 0L

    private var activeAttempts: List<StreamAttempt> = emptyList()
    private var attemptIndex: Int = 0
    private var attemptResume: Boolean = true
    private var attemptCaption: SubtitleOption? = null
    private var attemptAudioTrack: AudioOption? = null

    private val _state = MutableStateFlow(
        PlaybackUiState(
            selectedQuality = prefs.state.value.defaultQuality,
            playbackSpeed = prefs.state.value.playbackSpeed,
        ),
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    val mediaController: Player? get() = controller

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying && _state.value.isPlaying) savePosition()
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onRenderedFirstFrame() {
            if (!_state.value.hasRenderedFirstFrame) {
                _state.value = _state.value.copy(hasRenderedFirstFrame = true, isBuffering = false)
            }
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
            val current = _state.value
            val details = current.details
            val mc = controller
            if (!current.isOfflineFile && details != null && mc != null && attemptIndex + 1 < activeAttempts.size) {
                val resumePos = mc.currentPosition.coerceAtLeast(_progress.value.positionMs)
                fallbackJob?.cancel()
                fallbackJob = scope.launch {
                    val recovered = tryAttemptsFrom(
                        mc = mc,
                        details = details,
                        startIndex = attemptIndex + 1,
                        audioOnly = current.audioOnly,
                        startMs = resumePos,
                        resume = attemptResume,
                        caption = attemptCaption,
                        selectedTrack = attemptAudioTrack,
                    )
                    if (!recovered) {
                        surfaceError(error)
                    }
                }
                return
            }
            surfaceError(error)
        }
    }

    private fun surfaceError(throwable: Throwable?) {
        val info = classifyPlaybackError(throwable, isOnlineProvider())
        _state.value = _state.value.copy(
            isLoading = false,
            isBuffering = false,
            isPlaying = false,
            errorTitle = info.title,
            error = info.message,
            canRetry = info.canRetry,
        )
    }

    /** Lazily binds MediaController before the first video tap to eliminate startup IPC wait. */
    fun warmUp() {
        if (controller != null) return
        scope.launch { runCatching { ensureController() } }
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
                val playing = mc?.isPlaying == true
                if (mc != null && current.activeVideo != null && !current.isLoading &&
                    current.error == null && mc.currentMediaItem?.mediaId == current.activeVideo.id
                ) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0L }
                        ?: (current.activeVideo.durationSec * 1000L)
                    val activeIdx = current.chapters.indexOfLast { it.startMs <= pos }

                    // SponsorBlock auto-skip
                    var skipNotice = current.lastSkipNotice
                    if (prefs.state.value.sponsorBlockEnabled && playing) {
                        val hit = current.sponsorSegments.firstOrNull {
                            pos >= it.startMs && pos < it.endMs - 600L && it.startMs != lastSkippedStartMs
                        }
                        if (hit != null) {
                            lastSkippedStartMs = hit.startMs
                            mc.seekTo(hit.endMs)
                            skipNotice = "Skipped ${hit.category}"
                        }
                    }

                    val next = PlaybackProgress(pos, dur, activeIdx)
                    if (next != _progress.value) _progress.value = next
                    if (current.isPlaying != playing || current.lastSkipNotice != skipNotice) {
                        _state.value = current.copy(isPlaying = playing, lastSkipNotice = skipNotice)
                    }

                    // Persist history every 5 seconds while playing
                    val now = System.currentTimeMillis()
                    if (playing && now - lastHistoryWriteMs > 5_000L) {
                        lastHistoryWriteMs = now
                        scope.launch { repo.recordHistory(current.activeVideo, pos, dur) }
                    }
                }
                delay(if (playing) 250L else 900L)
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
        forceRefresh: Boolean = false,
    ) {
        savePosition()
        loadJob?.cancel()
        switchJob?.cancel()
        fallbackJob?.cancel()
        activeAttempts = emptyList()
        attemptIndex = 0
        controller?.pause()
        controller?.clearMediaItems()
        lastSkippedStartMs = -1L
        val targetAudioOnly = forceAudioOnly
        val targetQuality = prefs.state.value.defaultQuality

        _state.value = _state.value.copy(
            activeVideo = video,
            details = null,
            isPlaying = false,
            isBuffering = true,
            hasRenderedFirstFrame = false,
            caption = null,
            audioTrack = null,
            audioFile = false,
            queue = if (enqueueRelated && _state.value.queue.none { it.id == video.id }) listOf(video) else _state.value.queue,
            isLoading = true,
            errorTitle = null,
            error = null,
            canRetry = true,
            audioOnly = targetAudioOnly,
            selectedQuality = targetQuality,
            chapters = emptyList(),
            sponsorSegments = emptyList(),
            isOfflineFile = false,
            lastSkipNotice = null,
        )
        _progress.value = PlaybackProgress(startMs, video.durationSec * 1000L)

        loadJob = scope.launch {
            try {
                val local = repo.localDownload(video.id)
                if (local != null && (!local.isAudioOnly || targetAudioOnly)) {
                    val mc = ensureController()
                    val item = buildMediaItem(Uri.fromFile(File(local.localPath)), video)
                    mc.setMediaItem(item, startMs)
                    mc.prepare()
                    mc.playWhenReady = resume
                    mc.setPlaybackSpeed(_state.value.playbackSpeed)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isOfflineFile = true,
                        audioFile = local.isAudioOnly,
                        selectedQuality = local.qualityLabel,
                    )
                } else {
                    // Bind MediaController and extract stream metadata concurrently to cut time-to-first-frame.
                    val (mc, details) = coroutineScope {
                        val mcDeferred = async { ensureController() }
                        val detailsDeferred = async { extractor.getStreamDetails(video.url, forceRefresh = forceRefresh) }
                        mcDeferred.await() to detailsDeferred.await()
                    }
                    ensureActive()
                    val queue = _state.value.queue
                    val updatedQueue = if (enqueueRelated && queue.size <= 1) {
                        (listOf(details.video) + details.relatedVideos).distinctBy { it.id }.take(11)
                    } else queue
                    _state.value = _state.value.copy(
                        activeVideo = details.video,
                        details = details,
                        chapters = details.chapters,
                        queue = updatedQueue,
                    )
                    applyStream(mc, details, targetQuality, targetAudioOnly, startMs, resume, null)
                    // Prefetch the next 2 videos in Up Next so transitions & related taps are near-instant.
                    val curIdx = updatedQueue.indexOfFirst { it.id == details.video.id }
                    updatedQueue.getOrNull(curIdx + 1)?.let { next -> extractor.prefetchStream(next.url) }
                    updatedQueue.getOrNull(curIdx + 2)?.let { next2 -> extractor.prefetchStream(next2.url) }
                    if (prefs.state.value.sponsorBlockEnabled) {
                        launch {
                            val segments = sponsorBlock.fetchSegments(details.video.id)
                            ensureActive()
                            _state.value = _state.value.copy(sponsorSegments = segments)
                        }
                    }
                }
                val active = _state.value.activeVideo ?: return@launch
                launch { repo.recordHistory(active, startMs, active.durationSec * 1000) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                surfaceError(e)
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
        audioTrack: AudioOption? = null,
    ) {
        val tracks = details.audioOptions.audioTracks()
        val selectedTrack = audioTrack ?: tracks.firstOrNull()
        val attempts = details.playbackAttempts(quality, audioOnly, audioTrack, isMeteredProvider())
        check(attempts.isNotEmpty()) { "No playable streams available" }

        activeAttempts = attempts
        attemptResume = resume
        attemptCaption = caption.takeUnless { audioOnly }
        attemptAudioTrack = selectedTrack

        val started = tryAttemptsFrom(
            mc = mc,
            details = details,
            startIndex = 0,
            audioOnly = audioOnly,
            startMs = startMs,
            resume = resume,
            caption = attemptCaption,
            selectedTrack = selectedTrack,
        )
        check(started) { "All stream fallbacks failed" }
    }

    private suspend fun tryAttemptsFrom(
        mc: MediaController,
        details: StreamDetails,
        startIndex: Int,
        audioOnly: Boolean,
        startMs: Long,
        resume: Boolean,
        caption: SubtitleOption?,
        selectedTrack: AudioOption?,
    ): Boolean {
        for (index in startIndex until activeAttempts.size) {
            val attempt = activeAttempts[index]
            attemptIndex = index
            try {
                executeAttempt(mc, details, attempt, audioOnly, startMs, resume, caption, selectedTrack)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Continue to next fallback candidate
            }
        }
        return false
    }

    private suspend fun executeAttempt(
        mc: MediaController,
        details: StreamDetails,
        attempt: StreamAttempt,
        audioOnly: Boolean,
        startMs: Long,
        resume: Boolean,
        caption: SubtitleOption?,
        selectedTrack: AudioOption?,
    ) {
        val preferredLang = when (attempt) {
            is StreamAttempt.Hls -> attempt.preferredLanguage
            is StreamAttempt.Merged -> attempt.audio.languageCode.orEmpty()
            is StreamAttempt.Audio -> attempt.audio.languageCode.orEmpty()
            is StreamAttempt.Progressive -> selectedTrack?.languageCode?.takeIf { it.isNotBlank() }
                ?: details.originalAudioLanguage()
        }

        when (attempt) {
            is StreamAttempt.Merged -> {
                val bundle = Bundle().apply {
                    putString(PlayerService.KEY_AUDIO_LANGUAGE, preferredLang)
                    putString(PlayerService.KEY_VIDEO_URL, attempt.video.url)
                    putString(PlayerService.KEY_AUDIO_URL, attempt.audio.url)
                    putLong(PlayerService.KEY_START_MS, startMs)
                    putString(PlayerService.KEY_TITLE, details.video.title)
                    putString(PlayerService.KEY_ARTIST, details.video.channelName)
                    putString(PlayerService.KEY_ARTWORK, details.video.thumbnailUrl)
                    putString("mediaId", details.video.id)
                    putBoolean("resume", resume)
                    putString("caption", caption?.url)
                    putString("language", caption?.languageCode)
                    putString("captionType", caption?.mimeType)
                }
                val result = mc.sendCustomCommand(
                    SessionCommand(PlayerService.CMD_SET_MERGED_SOURCE, Bundle.EMPTY),
                    bundle,
                ).await()
                check(result.resultCode == SessionResult.RESULT_SUCCESS)
            }
            is StreamAttempt.Hls -> {
                mc.sendCustomCommand(
                    SessionCommand(PlayerService.CMD_SET_AUDIO_LANGUAGE, Bundle.EMPTY),
                    Bundle().apply { putString(PlayerService.KEY_AUDIO_LANGUAGE, preferredLang) },
                ).await()
                val item = buildMediaItem(Uri.parse(attempt.url), details.video).buildUpon()
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                if (caption != null) {
                    item.setSubtitleConfigurations(listOf(mediaCaption(caption.url, caption.languageCode, caption.mimeType)))
                }
                mc.setMediaItem(item.build(), startMs)
                mc.prepare()
                mc.playWhenReady = resume
            }
            is StreamAttempt.Progressive -> {
                mc.sendCustomCommand(
                    SessionCommand(PlayerService.CMD_SET_AUDIO_LANGUAGE, Bundle.EMPTY),
                    Bundle().apply { putString(PlayerService.KEY_AUDIO_LANGUAGE, preferredLang) },
                ).await()
                val item = buildMediaItem(Uri.parse(attempt.video.url), details.video).buildUpon()
                if (caption != null && !audioOnly) {
                    item.setSubtitleConfigurations(listOf(mediaCaption(caption.url, caption.languageCode, caption.mimeType)))
                }
                mc.setMediaItem(item.build(), startMs)
                mc.prepare()
                mc.playWhenReady = resume
            }
            is StreamAttempt.Audio -> {
                mc.sendCustomCommand(
                    SessionCommand(PlayerService.CMD_SET_AUDIO_LANGUAGE, Bundle.EMPTY),
                    Bundle().apply { putString(PlayerService.KEY_AUDIO_LANGUAGE, preferredLang) },
                ).await()
                val item = buildMediaItem(Uri.parse(attempt.audio.url), details.video)
                mc.setMediaItem(item, startMs)
                mc.prepare()
                mc.playWhenReady = resume
            }
        }

        mc.setPlaybackSpeed(_state.value.playbackSpeed)
        val activeTrack = when (attempt) {
            is StreamAttempt.Merged -> attempt.audio
            is StreamAttempt.Audio -> attempt.audio
            else -> selectedTrack
        }
        _state.value = _state.value.copy(
            isLoading = false,
            errorTitle = null,
            error = null,
            canRetry = true,
            selectedQuality = attempt.qualityLabel,
            audioOnly = audioOnly,
            bitrateKbps = activeTrack?.bitrateKbps ?: attempt.bitrateKbps,
            caption = caption,
            audioTrack = activeTrack,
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
        val target = ms.coerceAtLeast(0L)
        controller?.seekTo(target)
        _progress.value = _progress.value.copy(positionMs = target)
    }

    fun seekBy(deltaMs: Long) {
        val cur = _progress.value
        val target = (cur.positionMs + deltaMs).coerceIn(0L, cur.durationMs.coerceAtLeast(0L))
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
            state.activeVideo?.let { play(it, _progress.value.positionMs, audioOnly, resume = resume) }
            return
        }
        if (state.isOfflineFile) {
            _state.value = state.copy(audioOnly = audioOnly)
        } else {
            switchSource(audioOnly = audioOnly)
        }
    }

    fun setCaption(caption: SubtitleOption?) = switchSource(caption = caption)

    fun setAudioTrack(track: AudioOption) = switchSource(audioTrack = track)

    private fun switchSource(
        quality: String = _state.value.selectedQuality,
        audioOnly: Boolean = _state.value.audioOnly,
        caption: SubtitleOption? = _state.value.caption,
        audioTrack: AudioOption? = _state.value.audioTrack,
    ) {
        val mc = controller ?: return
        val state = _state.value
        val details = state.details ?: return
        val pos = mc.currentPosition.coerceAtLeast(0)
        val resume = mc.playWhenReady
        switchJob?.cancel()
        fallbackJob?.cancel()
        _state.value = state.copy(isLoading = true, audioOnly = audioOnly, errorTitle = null, error = null)
        switchJob = scope.launch {
            try {
                applyStream(mc, details, quality, audioOnly, pos, resume, caption, audioTrack)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                surfaceError(e)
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
        fallbackJob?.cancel()
        tickerJob?.cancel()
        activeAttempts = emptyList()
        attemptIndex = 0
        controller?.removeListener(playerListener)
        controller?.stop()
        controller?.clearMediaItems()
        controller?.release()
        controller = null
        _state.value = PlaybackUiState(
            selectedQuality = prefs.state.value.defaultQuality,
            playbackSpeed = prefs.state.value.playbackSpeed,
        )
        _progress.value = PlaybackProgress()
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
        if (_progress.value.positionMs > 4_000L) {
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
