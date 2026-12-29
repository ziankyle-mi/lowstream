package dev.lowstream.app.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.StatFs
import dev.lowstream.app.model.BookmarkItem
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.DismissedVideo
import dev.lowstream.app.model.DownloadItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.LocalPlaylist
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.playback.MediaCache
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LocalRepository(private val context: Context) {
    private val dbHelper = LowstreamDatabase(context)

    private val _subscriptions = MutableStateFlow<List<ChannelItem>>(emptyList())
    val subscriptions: StateFlow<List<ChannelItem>> = _subscriptions.asStateFlow()

    private val _history = MutableStateFlow<List<VideoItem>>(emptyList())
    val history: StateFlow<List<VideoItem>> = _history.asStateFlow()

    private val _watchLater = MutableStateFlow<List<VideoItem>>(emptyList())
    val watchLater: StateFlow<List<VideoItem>> = _watchLater.asStateFlow()

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists: StateFlow<List<LocalPlaylist>> = _playlists.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val bookmarks: StateFlow<List<BookmarkItem>> = _bookmarks.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _notInterested = MutableStateFlow<List<DismissedVideo>>(emptyList())
    val notInterested: StateFlow<List<DismissedVideo>> = _notInterested.asStateFlow()

    private val io = Dispatchers.IO.limitedParallelism(1)
    private val initialRead = CoroutineScope(SupervisorJob() + io).launch { refreshAllSync() }

    suspend fun awaitReady() = initialRead.join()

    private fun refreshAllSync() {
        val db = dbHelper.readableDatabase
        _subscriptions.value = readSubscriptions(db)
        _history.value = readHistory(db)
        _watchLater.value = readWatchLater(db)
        _playlists.value = readPlaylists(db)
        _bookmarks.value = readBookmarks(db)
        _downloads.value = readDownloads(db)
        _notInterested.value = readNotInterested(db)
    }

    suspend fun toggleSubscription(channel: ChannelItem): Boolean = withContext(io) {
        val db = dbHelper.writableDatabase
        val existing = isSubscribedSync(channel.url)
        if (existing) {
            db.delete("subscriptions", "url = ?", arrayOf(channel.url))
        } else {
            val cv = ContentValues().apply {
                put("url", channel.url)
                put("id", channel.id)
                put("name", channel.name)
                put("avatar_url", channel.avatarUrl)
                put("subscriber_count", channel.subscriberCount)
                put("video_count", channel.videoCount)
                put("description", channel.description)
                put("subscribed_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("subscriptions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        _subscriptions.value = readSubscriptions(db)
        !existing
    }

    fun isSubscribed(channelUrl: String): Boolean =
        _subscriptions.value.any { it.url == channelUrl }

    private fun isSubscribedSync(channelUrl: String): Boolean {
        val db = dbHelper.readableDatabase
        db.rawQuery("SELECT 1 FROM subscriptions WHERE url = ? LIMIT 1", arrayOf(channelUrl)).use {
            return it.moveToFirst()
        }
    }

    suspend fun recordHistory(video: VideoItem, positionMs: Long, durationMs: Long) =
        withContext(io) {
            val db = dbHelper.writableDatabase
            val progress = DatabaseLogic.computeWatchProgress(positionMs, durationMs)
            val cv = ContentValues().apply {
                put("video_id", video.id)
                put("url", video.url)
                put("title", video.title)
                put("channel_name", video.channelName)
                put("channel_url", video.channelUrl)
                put("channel_avatar_url", video.channelAvatarUrl)
                put("thumbnail_url", video.thumbnailUrl)
                put("duration_sec", video.durationSec)
                put("view_count", video.viewCount)
                put("uploaded_text", video.uploadedText)
                put("position_ms", positionMs.coerceAtLeast(0L))
                put("watched_progress", progress)
                put("watched_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            _history.value = readHistory(db)
        }

    suspend fun toggleWatchLater(video: VideoItem): Boolean = withContext(io) {
        val db = dbHelper.writableDatabase
        val saved = _watchLater.value.any { it.id == video.id }
        if (saved) {
            db.delete("watch_later", "video_id = ?", arrayOf(video.id))
        } else {
            val cv = ContentValues().apply {
                put("video_id", video.id)
                put("url", video.url)
                put("title", video.title)
                put("channel_name", video.channelName)
                put("channel_url", video.channelUrl)
                put("thumbnail_url", video.thumbnailUrl)
                put("duration_sec", video.durationSec)
                put("view_count", video.viewCount)
                put("uploaded_text", video.uploadedText)
                put("added_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("watch_later", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        _watchLater.value = readWatchLater(db)
        !saved
    }

    fun isInWatchLater(videoId: String): Boolean = _watchLater.value.any { it.id == videoId }

    suspend fun createPlaylist(name: String): Long = withContext(io) {
        val clean = DatabaseLogic.normalizePlaylistName(name) ?: return@withContext -1L
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("name", clean)
            put("created_at", System.currentTimeMillis())
        }
        val id = db.insertWithOnConflict("playlists", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        _playlists.value = readPlaylists(db)
        id
    }

    suspend fun addToPlaylist(playlistId: Long, video: VideoItem) = withContext(io) {
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("playlist_id", playlistId)
            put("video_id", video.id)
            put("url", video.url)
            put("title", video.title)
            put("channel_name", video.channelName)
            put("channel_url", video.channelUrl)
            put("thumbnail_url", video.thumbnailUrl)
            put("duration_sec", video.durationSec)
            put("position", System.currentTimeMillis())
        }
        db.insertWithOnConflict("playlist_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _playlists.value = readPlaylists(db)
    }

    suspend fun removeFromPlaylist(playlistId: Long, videoId: String) = withContext(io) {
        val db = dbHelper.writableDatabase
        db.delete("playlist_items", "playlist_id = ? AND video_id = ?", arrayOf(playlistId.toString(), videoId))
        _playlists.value = readPlaylists(db)
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(io) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val args = arrayOf(playlistId.toString())
            db.delete("playlist_items", "playlist_id = ?", args)
            db.delete("playlists", "id = ?", args)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _playlists.value = readPlaylists(db)
    }

    suspend fun getPlaylistVideos(playlistId: Long): List<VideoItem> = withContext(io) {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<VideoItem>()
        db.rawQuery(
            "SELECT video_id, url, title, channel_name, channel_url, thumbnail_url, duration_sec FROM playlist_items WHERE playlist_id = ? ORDER BY position DESC",
            arrayOf(playlistId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VideoItem(
                        id = c.getString(0),
                        url = c.getString(1),
                        title = c.getString(2),
                        channelName = c.getString(3),
                        channelUrl = c.getString(4),
                        thumbnailUrl = c.getString(5),
                        durationSec = c.getLong(6),
                    ),
                )
            }
        }
        list
    }

    suspend fun addBookmark(video: VideoItem, positionMs: Long, note: String = "") =
        withContext(io) {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("video_id", video.id)
                put("url", video.url)
                put("title", video.title)
                put("channel_name", video.channelName)
                put("channel_url", video.channelUrl)
                put("thumbnail_url", video.thumbnailUrl)
                put("duration_sec", video.durationSec)
                put("position_ms", positionMs.coerceAtLeast(0L))
                put("note", DatabaseLogic.defaultBookmarkNote(positionMs, note))
                put("created_at", System.currentTimeMillis())
            }
            db.insert("bookmarks", null, cv)
            _bookmarks.value = readBookmarks(db)
        }

    suspend fun deleteBookmark(id: Long) = withContext(io) {
        val db = dbHelper.writableDatabase
        db.delete("bookmarks", "id = ?", arrayOf(id.toString()))
        _bookmarks.value = readBookmarks(db)
    }

    suspend fun upsertDownload(item: DownloadItem) = withContext(io) {
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("video_id", item.video.id)
            put("url", item.video.url)
            put("title", item.video.title)
            put("channel_name", item.video.channelName)
            put("channel_url", item.video.channelUrl)
            put("thumbnail_url", item.video.thumbnailUrl)
            put("duration_sec", item.video.durationSec)
            put("local_path", item.localPath)
            put("quality_label", item.qualityLabel)
            put("is_audio_only", if (item.isAudioOnly) 1 else 0)
            put("size_bytes", item.sizeBytes)
            put("progress", item.progress)
            put("status", item.status.name)
            put("created_at", item.createdAt)
        }
        db.insertWithOnConflict("downloads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _downloads.value = readDownloads(db)
    }

    suspend fun updateDownloadProgress(videoId: String, progress: Float, sizeBytes: Long, status: DownloadStatus, localPath: String? = null, quality: String? = null, owner: String? = null) =
        withContext(io) {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("progress", progress)
                put("size_bytes", sizeBytes)
                put("status", status.name)
                if (localPath != null) put("local_path", localPath)
            }
            if (quality != null) cv.put("quality_label", quality)
            val rows = if (owner == null) db.update("downloads", cv, "video_id = ?", arrayOf(videoId))
                else db.update("downloads", cv, "video_id = ? AND local_path = ?", arrayOf(videoId, owner))
            _downloads.value = readDownloads(db)
            rows > 0
        }

    suspend fun deleteDownload(videoId: String) = withContext(io) {
        val item = _downloads.value.firstOrNull { it.video.id == videoId }
        if (item != null && item.localPath.isNotBlank()) {
            runCatching { File(item.localPath).delete() }
        }
        val db = dbHelper.writableDatabase
        db.delete("downloads", "video_id = ?", arrayOf(videoId))
        _downloads.value = readDownloads(db)
    }

    suspend fun localDownload(videoId: String): DownloadItem? = withContext(io) {
        val item = _downloads.value.firstOrNull {
            it.video.id == videoId && it.status == DownloadStatus.COMPLETED
        } ?: return@withContext null
        if (File(item.localPath).length() > 0) item else {
            updateDownloadProgress(videoId, 0f, 0L, DownloadStatus.FAILED)
            null
        }
    }

    fun storageStats(): Pair<Long, Long> {
        val usedOffline = _downloads.value
            .filter { it.status == DownloadStatus.COMPLETED }
            .sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val freeBytes = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
        return usedOffline to freeBytes
    }

    fun cacheSizeBytes(): Long = directorySize(context.cacheDir)

    suspend fun clearCache() = withContext(io) {
        MediaCache.clearAll(context)
        context.cacheDir.listFiles()?.forEach { file ->
            if (file.name != MediaCache.DIR_NAME) file.deleteRecursively()
        }
    }

    suspend fun clearHistory() = withContext(io) {
        val db = dbHelper.writableDatabase
        db.delete("history", null, null)
        _history.value = emptyList()
    }

    suspend fun markNotInterested(video: VideoItem) = withContext(io) {
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("video_id", video.id)
            put("title", video.title)
            put("channel_name", video.channelName)
            put("channel_url", video.channelUrl)
            put("created_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("not_interested", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _notInterested.value = readNotInterested(db)
    }

    suspend fun restoreNotInterested(videoId: String) = withContext(io) {
        val db = dbHelper.writableDatabase
        db.delete("not_interested", "video_id = ?", arrayOf(videoId))
        _notInterested.value = readNotInterested(db)
    }

    suspend fun clearNotInterested() = withContext(io) {
        val db = dbHelper.writableDatabase
        db.delete("not_interested", null, null)
        _notInterested.value = emptyList()
    }

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { directorySize(it) } ?: 0L
    }

    private fun readSubscriptions(db: SQLiteDatabase): List<ChannelItem> {
        val list = mutableListOf<ChannelItem>()
        db.rawQuery(
            "SELECT id, url, name, avatar_url, subscriber_count, video_count, description FROM subscriptions ORDER BY subscribed_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChannelItem(
                        id = c.getString(0),
                        url = c.getString(1),
                        name = c.getString(2),
                        avatarUrl = c.getString(3),
                        subscriberCount = c.getLong(4),
                        videoCount = c.getLong(5),
                        description = c.getString(6),
                    ),
                )
            }
        }
        return list
    }

    private fun readHistory(db: SQLiteDatabase): List<VideoItem> {
        val list = mutableListOf<VideoItem>()
        db.rawQuery(
            "SELECT video_id, url, title, channel_name, channel_url, channel_avatar_url, thumbnail_url, duration_sec, view_count, uploaded_text, position_ms, watched_progress FROM history ORDER BY watched_at DESC LIMIT 40",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VideoItem(
                        id = c.getString(0),
                        url = c.getString(1),
                        title = c.getString(2),
                        channelName = c.getString(3),
                        channelUrl = c.getString(4),
                        channelAvatarUrl = c.getString(5),
                        thumbnailUrl = c.getString(6),
                        durationSec = c.getLong(7),
                        viewCount = c.getLong(8),
                        uploadedText = c.getString(9),
                        lastPositionMs = c.getLong(10),
                        watchedProgress = c.getFloat(11),
                    ),
                )
            }
        }
        return list
    }

    private fun readWatchLater(db: SQLiteDatabase): List<VideoItem> {
        val list = mutableListOf<VideoItem>()
        db.rawQuery(
            "SELECT video_id, url, title, channel_name, channel_url, thumbnail_url, duration_sec, view_count, uploaded_text FROM watch_later ORDER BY added_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VideoItem(
                        id = c.getString(0),
                        url = c.getString(1),
                        title = c.getString(2),
                        channelName = c.getString(3),
                        channelUrl = c.getString(4),
                        thumbnailUrl = c.getString(5),
                        durationSec = c.getLong(6),
                        viewCount = c.getLong(7),
                        uploadedText = c.getString(8),
                    ),
                )
            }
        }
        return list
    }

    private fun readPlaylists(db: SQLiteDatabase): List<LocalPlaylist> {
        val list = mutableListOf<LocalPlaylist>()
        db.rawQuery(
            """
            SELECT p.id, p.name, COUNT(i.video_id)
            FROM playlists p
            LEFT JOIN playlist_items i ON i.playlist_id = p.id
            GROUP BY p.id
            ORDER BY p.created_at DESC
            """.trimIndent(),
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(LocalPlaylist(c.getLong(0), c.getString(1), c.getInt(2)))
            }
        }
        return list
    }

    private fun readBookmarks(db: SQLiteDatabase): List<BookmarkItem> {
        val list = mutableListOf<BookmarkItem>()
        db.rawQuery(
            "SELECT id, video_id, url, title, channel_name, channel_url, thumbnail_url, duration_sec, position_ms, note, created_at FROM bookmarks ORDER BY created_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    BookmarkItem(
                        id = c.getLong(0),
                        video = VideoItem(
                            id = c.getString(1),
                            url = c.getString(2),
                            title = c.getString(3),
                            channelName = c.getString(4),
                            channelUrl = c.getString(5),
                            thumbnailUrl = c.getString(6),
                            durationSec = c.getLong(7),
                        ),
                        positionMs = c.getLong(8),
                        note = c.getString(9),
                        createdAt = c.getLong(10),
                    ),
                )
            }
        }
        return list
    }

    private fun readDownloads(db: SQLiteDatabase): List<DownloadItem> {
        val list = mutableListOf<DownloadItem>()
        db.rawQuery(
            "SELECT video_id, url, title, channel_name, channel_url, thumbnail_url, duration_sec, local_path, quality_label, is_audio_only, size_bytes, progress, status, created_at FROM downloads ORDER BY created_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val status = runCatching { DownloadStatus.valueOf(c.getString(12)) }.getOrDefault(DownloadStatus.FAILED)
                list.add(
                    DownloadItem(
                        video = VideoItem(
                            id = c.getString(0),
                            url = c.getString(1),
                            title = c.getString(2),
                            channelName = c.getString(3),
                            channelUrl = c.getString(4),
                            thumbnailUrl = c.getString(5),
                            durationSec = c.getLong(6),
                        ),
                        localPath = c.getString(7),
                        qualityLabel = c.getString(8),
                        isAudioOnly = c.getInt(9) == 1,
                        sizeBytes = c.getLong(10),
                        progress = c.getFloat(11),
                        status = status,
                        createdAt = c.getLong(13),
                    ),
                )
            }
        }
        return list
    }

    private fun readNotInterested(db: SQLiteDatabase): List<DismissedVideo> {
        val list = mutableListOf<DismissedVideo>()
        db.rawQuery(
            "SELECT video_id, title, channel_name, channel_url, created_at FROM not_interested ORDER BY created_at DESC LIMIT 200",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    DismissedVideo(
                        videoId = c.getString(0),
                        title = c.getString(1),
                        channelName = c.getString(2),
                        channelUrl = c.getString(3),
                        createdAt = c.getLong(4),
                    ),
                )
            }
        }
        return list
    }

}
