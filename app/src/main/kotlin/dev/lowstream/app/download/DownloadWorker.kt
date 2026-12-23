package dev.lowstream.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.lowstream.app.LowstreamApp
import dev.lowstream.app.R
import dev.lowstream.app.model.DownloadItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.downloadSource
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext
import okhttp3.Request

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as LowstreamApp
        val repo = app.container.repo
        val extractor = app.container.extractor
        val okHttp = app.container.downloader.client

        val videoId = inputData.getString(KEY_VIDEO_ID) ?: return@withContext Result.failure()
        val videoUrl = inputData.getString(KEY_VIDEO_URL) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val audioOnly = inputData.getBoolean(KEY_AUDIO_ONLY, false)
        val quality = inputData.getString(KEY_QUALITY) ?: "1080p"

        val temp = pendingFile(applicationContext, id.toString())
        val owner = temp.absolutePath
        var finalFile: File? = null
        var completed = false
        try {
            if (!repo.updateDownloadProgress(videoId, 0f, 0L, DownloadStatus.DOWNLOADING, owner = owner)) {
                return@withContext Result.failure()
            }
            ensureChannel()
            val notifId = (videoId.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
            setForeground(createForegroundInfo(notifId, title, 0, true))
            val source = extractor.getStreamDetails(videoUrl).downloadSource(audioOnly, quality)
                ?: error("No compatible download")
            temp.parentFile?.mkdirs()
            val out = File(temp.parentFile, "$id.${source.extension}")
            finalFile = out
            val request = Request.Builder().url(source.url).build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = checkNotNull(response.body)
                val total = body.contentLength()
                var count = 0L
                var last = 0
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            count += n
                            if (total > 0) {
                                val pct = (100 * count / total).toInt().coerceIn(0, 99)
                                if (pct >= last + 2) {
                                    last = pct
                                    setForeground(createForegroundInfo(notifId, title, pct, false))
                                    check(repo.updateDownloadProgress(videoId, pct / 100f, count,
                                        DownloadStatus.DOWNLOADING, owner = owner))
                                }
                            }
                        }
                    }
                }
                if (count == 0L || (total >= 0 && count != total)) throw IOException("Incomplete download")
            }
            verifyTracks(temp, audioOnly)
            ensureActive()
            withContext(NonCancellable) {
                check(temp.renameTo(out))
                completed = repo.updateDownloadProgress(videoId, 1f, out.length(), DownloadStatus.COMPLETED,
                    out.absolutePath, source.label, owner)
            }
            if (completed) Result.success() else Result.failure()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val retry = e is IOException && runAttemptCount < 2
            repo.updateDownloadProgress(videoId, 0f, 0L,
                if (retry) DownloadStatus.QUEUED else DownloadStatus.FAILED, owner = owner)
            if (retry) Result.retry() else Result.failure()
        } finally {
            temp.delete()
            if (!completed) finalFile?.delete()
        }
    }

    private fun verifyTracks(file: File, audioOnly: Boolean) {
        val media = MediaExtractor()
        try {
            media.setDataSource(file.absolutePath)
            val types = (0 until media.trackCount).map {
                media.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
            }
            check(types.any { it.startsWith("audio/") })
            check(audioOnly || types.any { it.startsWith("video/") })
        } finally {
            media.release()
        }
    }

    private fun createForegroundInfo(notifId: Int, title: String, pct: Int, indeterminate: Boolean): ForegroundInfo {
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifBlank { "Downloading" })
            .setContentText(if (indeterminate) "Preparing stream…" else "$pct% offline")
            .setProgress(100, pct, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notif)
        }
    }

    private fun ensureChannel() {
        val mgr = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.download_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) },
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "lowstream_downloads"
        private const val KEY_VIDEO_ID = "video_id"
        private const val KEY_VIDEO_URL = "video_url"
        private const val KEY_TITLE = "title"
        private const val KEY_AUDIO_ONLY = "audio_only"
        private const val KEY_QUALITY = "quality"

        private fun pendingFile(context: Context, id: String) = File(context.filesDir, "downloads/$id.part")

        suspend fun remove(context: Context, videoId: String) {
            WorkManager.getInstance(context).cancelUniqueWork("download_$videoId").result.await()
            (context.applicationContext as LowstreamApp).container.repo.deleteDownload(videoId)
        }

        suspend fun enqueue(context: Context, video: VideoItem, audioOnly: Boolean, quality: String) {
            val repo = (context.applicationContext as LowstreamApp).container.repo
            repo.awaitReady()
            val current = repo.downloads.value.firstOrNull { it.video.id == video.id }
            if (current != null && current.status != DownloadStatus.FAILED) return
            val data = Data.Builder()
                .putString(KEY_VIDEO_ID, video.id)
                .putString(KEY_VIDEO_URL, video.url)
                .putString(KEY_TITLE, video.title.take(250))
                .putBoolean(KEY_AUDIO_ONLY, audioOnly)
                .putString(KEY_QUALITY, quality)
                .build()

            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(data)
                .addTag("dl_${video.id}")
                .build()

            val owner = pendingFile(context, request.id.toString()).absolutePath
            repo.upsertDownload(DownloadItem(video, owner, if (audioOnly) "Audio" else quality, audioOnly,
                0L, 0f, DownloadStatus.QUEUED, System.currentTimeMillis()))
            try {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "download_${video.id}", ExistingWorkPolicy.REPLACE, request,
                ).result.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                repo.updateDownloadProgress(video.id, 0f, 0L, DownloadStatus.FAILED, owner = owner)
            }
        }
    }
}
