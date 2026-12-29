package dev.lowstream.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.lowstream.app.data.db.LocalRepository
import dev.lowstream.app.data.extractor.OkHttpDownloader
import dev.lowstream.app.data.extractor.SponsorBlockClient
import dev.lowstream.app.data.extractor.YouTubeExtractor
import dev.lowstream.app.data.prefs.PrefsStore
import dev.lowstream.app.download.DownloadWorker
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.playback.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AppContainer(val appContext: Context) {
    val prefs = PrefsStore(appContext)
    val repo = LocalRepository(appContext)
    val downloader = OkHttpDownloader()
    val extractor = YouTubeExtractor(downloader)
    val sponsorBlock = SponsorBlockClient(downloader.client)
    val playback = PlaybackController(appContext, extractor, sponsorBlock, repo, prefs, ::isOnline, ::isMetered)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadsLock = Mutex()

    fun removeDownload(id: String) {
        scope.launch { downloadsLock.withLock { DownloadWorker.remove(appContext, id) } }
    }

    fun startDownload(video: VideoItem, audioOnly: Boolean) {
        scope.launch {
            downloadsLock.withLock {
                DownloadWorker.enqueue(appContext, video, audioOnly, prefs.state.value.defaultQuality)
            }
        }
    }

    val online = callbackFlow {
        val cm = requireNotNull(appContext.getSystemService(ConnectivityManager::class.java))
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }
            override fun onLost(network: Network) { trySend(false) }
        }
        cm.registerDefaultNetworkCallback(callback)
        trySend(isOnline())
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun isMetered(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }
}
