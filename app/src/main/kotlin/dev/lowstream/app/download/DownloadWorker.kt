package dev.lowstream.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.lowstream.app.LowstreamApp
import dev.lowstream.app.R
import dev.lowstream.app.model.DownloadItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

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
        val channelName = inputData.getString(KEY_CHANNEL_NAME).orEmpty()
        val channelUrl = inputData.getString(KEY_CHANNEL_URL).orEmpty()
        val thumb = inputData.getString(KEY_THUMB).orEmpty()
        val durationSec = inputData.getLong(KEY_DURATION, 0L)
        val audioOnly = inputData.getBoolean(KEY_AUDIO_ONLY, false)
        val quality = inputData.getString(KEY_QUALITY) ?: "1080p"

        val video = VideoItem(
            id = videoId,
            url = videoUrl,
            title = title,
            channelName = channelName,
            channelUrl = channelUrl,
            thumbnailUrl = thumb,
            durationSec = durationSec,
        )

        ensureChannel()
        val notifId = videoId.hashCode()
        setForeground(createForegroundInfo(notifId, title, 0, true))

        repo.upsertDownload(
            DownloadItem(
                video = video,
                localPath = "",
                qualityLabel = if (audioOnly) "Audio" else quality,
                isAudioOnly = audioOnly,
                sizeBytes = 0L,
                progress = 0f,
                status = DownloadStatus.DOWNLOADING,
                createdAt = System.currentTimeMillis(),
            ),
        )

        val details = runCatching { extractor.getStreamDetails(videoUrl) }.getOrElse {
            repo.updateDownloadProgress(videoId, 0f, 0L, DownloadStatus.FAILED)
            return@withContext Result.failure()
        }

        val targetHeight = quality.filter { it.isDigit() }.toIntOrNull() ?: 720
        val downloadUrl = if (audioOnly) {
            details.audioOptions.firstOrNull()?.url
        } else {
            val muxed = details.videoOptions.filter { !it.isVideoOnly }
            muxed.filter { it.height <= targetHeight }.maxByOrNull { it.height }?.url
                ?: muxed.firstOrNull()?.url
                ?: details.audioOptions.firstOrNull()?.url
        } ?: run {
            repo.updateDownloadProgress(videoId, 0f, 0L, DownloadStatus.FAILED)
            return@withContext Result.failure()
        }

        val ext = if (audioOnly) "m4a" else "mp4"
        val outDir = File(applicationContext.filesDir, "downloads").apply { mkdirs() }
        val outFile = File(outDir, "$videoId.$ext")

        runCatching {
            val req = Request.Builder().url(downloadUrl).build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty body")
                val total = body.contentLength()
                var readTotal = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (!isStopped) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            readTotal += n
                            if (total > 0L) {
                                val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct && pct % 2 == 0) {
                                    lastPct = pct
                                    setForeground(createForegroundInfo(notifId, title, pct, false))
                                    repo.updateDownloadProgress(
                                        videoId,
                                        pct / 100f,
                                        readTotal,
                                        DownloadStatus.DOWNLOADING,
                                        outFile.absolutePath,
                                    )
                                }
                            }
                        }
                    }
                }

                if (isStopped) {
                    outFile.delete()
                    repo.updateDownloadProgress(videoId, 0f, 0L, DownloadStatus.FAILED)
                    return@withContext Result.failure()
                }

                repo.updateDownloadProgress(
                    videoId = videoId,
                    progress = 1f,
                    sizeBytes = outFile.length(),
                    status = DownloadStatus.COMPLETED,
                    localPath = outFile.absolutePath,
                )
            }
            Result.success()
        }.getOrElse {
            outFile.delete()
            repo.updateDownloadProgress(videoId, 0f, 0L, DownloadStatus.FAILED)
            Result.failure()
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
    }

    companion object {
        const val CHANNEL_ID = "lowstream_downloads"
        private const val KEY_VIDEO_ID = "video_id"
        private const val KEY_VIDEO_URL = "video_url"
        private const val KEY_TITLE = "title"
        private const val KEY_CHANNEL_NAME = "channel_name"
        private const val KEY_CHANNEL_URL = "channel_url"
        private const val KEY_THUMB = "thumb"
        private const val KEY_DURATION = "duration"
        private const val KEY_AUDIO_ONLY = "audio_only"
        private const val KEY_QUALITY = "quality"

        fun enqueue(context: Context, video: VideoItem, audioOnly: Boolean, quality: String) {
            val data = Data.Builder()
                .putString(KEY_VIDEO_ID, video.id)
                .putString(KEY_VIDEO_URL, video.url)
                .putString(KEY_TITLE, video.title)
                .putString(KEY_CHANNEL_NAME, video.channelName)
                .putString(KEY_CHANNEL_URL, video.channelUrl)
                .putString(KEY_THUMB, video.thumbnailUrl)
                .putLong(KEY_DURATION, video.durationSec)
                .putBoolean(KEY_AUDIO_ONLY, audioOnly)
                .putString(KEY_QUALITY, quality)
                .build()

            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(data)
                .addTag("dl_${video.id}")
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "download_${video.id}",
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
