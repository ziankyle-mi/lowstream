package dev.lowstream.app.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.lowstream.app.MainActivity
import dev.lowstream.app.R
import dev.lowstream.app.data.extractor.OkHttpDownloader
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
class PlayerService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    lateinit var player: ExoPlayer
        private set
    private lateinit var trackSelector: DefaultTrackSelector
    private lateinit var sourceFactory: DefaultDataSource.Factory

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        trackSelector = DefaultTrackSelector(this)
        // Empty preferred language stops ExoPlayer from picking a dubbed audio track
        // based on the device locale; applyStream pins the video's original language when known.
        trackSelector.setParameters(trackSelector.buildUponParameters().setPreferredAudioLanguage(""))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 20_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 400,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000,
            )
            .setBackBuffer(15_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val streamingClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val httpFactory = OkHttpDataSource.Factory(streamingClient)
            .setUserAgent(OkHttpDownloader.USER_AGENT)
        val chunkedFactory = ChunkedRangeDataSource.Factory(httpFactory)
        val cachedHttpFactory = CacheDataSource.Factory()
            .setCache(MediaCache.get(this))
            .setUpstreamDataSourceFactory(chunkedFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        sourceFactory = DefaultDataSource.Factory(this, cachedHttpFactory)

        player = ExoPlayer.Builder(this)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(sourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                if (controller.uid != applicationInfo.uid) return super.onConnect(session, controller)
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(SessionCommand(CMD_SET_MERGED_SOURCE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_AUDIO_LANGUAGE, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (controller.uid == applicationInfo.uid && customCommand.customAction == CMD_SET_MERGED_SOURCE) {
                    val videoUrl = args.getString(KEY_VIDEO_URL).orEmpty()
                    val audioUrl = args.getString(KEY_AUDIO_URL).orEmpty()
                    if (!isAllowedStreamUrl(videoUrl) || !isAllowedStreamUrl(audioUrl)) {
                        return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
                    }
                    args.getString(KEY_AUDIO_LANGUAGE)?.let { language ->
                        trackSelector.setParameters(
                            trackSelector.buildUponParameters().setPreferredAudioLanguage(language),
                        )
                    }
                    val startMs = args.getLong(KEY_START_MS, 0L)
                    val title = args.getString(KEY_TITLE).orEmpty()
                    val artist = args.getString(KEY_ARTIST).orEmpty()
                    val artworkUri = args.getString(KEY_ARTWORK).orEmpty()

                    val metadata = MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .apply {
                            if (isAllowedStreamUrl(artworkUri)) {
                                setArtworkUri(android.net.Uri.parse(artworkUri))
                            }
                        }
                        .build()

                    val item = MediaItem.Builder().setUri(videoUrl).setMediaMetadata(metadata)
                        .setMediaId(args.getString("mediaId").orEmpty())
                    args.getString("caption")?.takeIf(::isAllowedStreamUrl)?.let { url ->
                        item.setSubtitleConfigurations(listOf(mediaCaption(url, args.getString("language").orEmpty(), args.getString("captionType").orEmpty())))
                    }
                    val videoSource = DefaultMediaSourceFactory(sourceFactory).createMediaSource(item.build())
                    val audioSource = ProgressiveMediaSource.Factory(sourceFactory)
                        .createMediaSource(MediaItem.fromUri(audioUrl))

                    player.setMediaSource(MergingMediaSource(videoSource, audioSource), startMs)
                    player.prepare()
                    player.playWhenReady = args.getBoolean("resume", true)
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                if (controller.uid == applicationInfo.uid && customCommand.customAction == CMD_SET_AUDIO_LANGUAGE) {
                    val language = args.getString(KEY_AUDIO_LANGUAGE).orEmpty()
                    trackSelector.setParameters(
                        trackSelector.buildUponParameters().setPreferredAudioLanguage(language),
                    )
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent)
            .setCallback(callback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaSession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun isAllowedStreamUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun ensureNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.playback_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) },
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "lowstream_playback"
        const val EXTRA_OPEN_PLAYER = "open_player"
        const val CMD_SET_MERGED_SOURCE = "dev.lowstream.app.SET_MERGED_SOURCE"
        const val CMD_SET_AUDIO_LANGUAGE = "dev.lowstream.app.SET_AUDIO_LANGUAGE"
        const val KEY_AUDIO_LANGUAGE = "audio_language"
        const val KEY_VIDEO_URL = "video_url"
        const val KEY_AUDIO_URL = "audio_url"
        const val KEY_START_MS = "start_ms"
        const val KEY_TITLE = "title"
        const val KEY_ARTIST = "artist"
        const val KEY_ARTWORK = "artwork"
    }
}
