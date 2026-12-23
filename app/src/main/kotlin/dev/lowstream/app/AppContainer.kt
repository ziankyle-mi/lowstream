package dev.lowstream.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.lowstream.app.data.db.LocalRepository
import dev.lowstream.app.data.extractor.OkHttpDownloader
import dev.lowstream.app.data.extractor.SponsorBlockClient
import dev.lowstream.app.data.extractor.YouTubeExtractor
import dev.lowstream.app.data.prefs.PrefsStore
import dev.lowstream.app.download.DownloadWorker
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.playback.PlaybackController

class AppContainer(val appContext: Context) {
    val prefs = PrefsStore(appContext)
    val repo = LocalRepository(appContext)
    val downloader = OkHttpDownloader()
    val extractor = YouTubeExtractor(downloader)
    val sponsorBlock = SponsorBlockClient(downloader.client)
    val playback = PlaybackController(appContext, extractor, sponsorBlock, repo, prefs)

    fun startDownload(video: VideoItem, audioOnly: Boolean) {
        DownloadWorker.enqueue(appContext, video, audioOnly, prefs.state.value.defaultQuality)
    }

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
