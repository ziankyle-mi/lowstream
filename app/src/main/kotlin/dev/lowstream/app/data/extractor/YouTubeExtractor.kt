package dev.lowstream.app.data.extractor

import dev.lowstream.app.model.AudioOption
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.PlaylistSummary
import dev.lowstream.app.model.SearchFilter
import dev.lowstream.app.model.StreamDetails
import dev.lowstream.app.model.StreamOption
import dev.lowstream.app.model.SubtitleOption
import dev.lowstream.app.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.atomic.AtomicBoolean

class YouTubeExtractor(downloader: OkHttpDownloader) {
    private val initialized = AtomicBoolean(false)

    init {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(downloader, Localization.DEFAULT, ContentCountry.DEFAULT)
        }
    }

    private val service get() = ServiceList.YouTube

    suspend fun search(query: String, filter: SearchFilter): Pair<List<VideoItem>, List<ChannelItem>> =
        withContext(Dispatchers.IO) {
            val contentFilter = when (filter) {
                SearchFilter.CHANNELS -> listOf("channels")
                SearchFilter.VIDEOS, SearchFilter.LONG_FORM -> listOf("videos")
            }
            val handler = service.searchQHFactory.fromQuery(query.trim(), contentFilter, "")
            val info = SearchInfo.getInfo(service, handler)
            val videos = mutableListOf<VideoItem>()
            val channels = mutableListOf<ChannelItem>()

            for (item in info.relatedItems) {
                when (item) {
                    is StreamInfoItem -> {
                        val v = item.toVideoItem()
                        if (filter != SearchFilter.LONG_FORM || v.durationSec >= 900L) {
                            videos.add(v)
                        }
                    }
                    is ChannelInfoItem -> channels.add(item.toChannelItem())
                    else -> Unit
                }
            }
            videos to channels
        }

    suspend fun feedForCategory(category: String): List<VideoItem> = withContext(Dispatchers.IO) {
        if (category.equals("All", ignoreCase = true)) {
            return@withContext runCatching {
                val kiosk = service.kioskList.defaultKioskExtractor
                kiosk.fetchPage()
                val items = kiosk.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem() }
                    .filter { it.durationSec >= 120L }
                if (items.size >= 5) items else searchVideosOnly("architecture design documentary essay")
            }.getOrElse {
                searchVideosOnly("architecture design documentary essay")
            }
        }
        val q = when (category) {
            "Architecture" -> "contemporary architecture documentary"
            "Design" -> "industrial design studio tour"
            "Essays" -> "video essay architecture art design"
            "Audio" -> "longform interview lecture podcast"
            else -> category
        }
        searchVideosOnly(q)
    }

    private suspend fun searchVideosOnly(query: String): List<VideoItem> =
        search(query, SearchFilter.VIDEOS).first

    suspend fun getStreamDetails(url: String): StreamDetails = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(service, url)
        val thumb = info.thumbnails.bestUrl()
        val avatar = info.uploaderAvatars.bestUrl()
        val video = VideoItem(
            id = Formatters.videoIdFromUrl(info.url.ifBlank { url }),
            url = info.url.ifBlank { url },
            title = info.name.orEmpty(),
            channelName = info.uploaderName.orEmpty(),
            channelUrl = info.uploaderUrl.orEmpty(),
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb,
            durationSec = info.duration.coerceAtLeast(0L),
            viewCount = info.viewCount,
            uploadedText = info.textualUploadDate.orEmpty(),
            uploadedTimestamp = info.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() ?: 0L,
        )

        val muxed = info.videoStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .map { s ->
                StreamOption(
                    label = s.resolution.ifBlank { "${s.height}p" },
                    height = s.height,
                    url = s.content,
                    isVideoOnly = false,
                    mimeType = s.format?.mimeType.orEmpty(),
                )
            }
        val videoOnly = info.videoOnlyStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .map { s ->
                StreamOption(
                    label = s.resolution.ifBlank { "${s.height}p" },
                    height = s.height,
                    url = s.content,
                    isVideoOnly = true,
                    mimeType = s.format?.mimeType.orEmpty(),
                )
            }
        val allVideo = (muxed + videoOnly)
            .sortedWith(compareByDescending<StreamOption> { !it.isVideoOnly }.thenByDescending { it.height })

        val audio = info.audioStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .sortedByDescending { it.averageBitrate }
            .map { a ->
                AudioOption(
                    bitrateKbps = a.averageBitrate.coerceAtLeast(0),
                    url = a.content,
                    mimeType = a.format?.mimeType.orEmpty(),
                )
            }

        val subtitles = info.subtitles.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .map { sub ->
                SubtitleOption(
                    languageCode = sub.languageTag.orEmpty(),
                    label = sub.displayLanguageName.ifBlank { sub.languageTag.orEmpty() },
                    url = sub.content,
                    mimeType = sub.format?.mimeType.orEmpty(),
                )
            }

        val chapters = info.streamSegments.orEmpty().map { seg ->
            Chapter(title = seg.title.orEmpty(), startMs = seg.startTimeSeconds * 1000L)
        }.sortedBy { it.startMs }

        val related = info.relatedItems.orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .map { it.toVideoItem() }

        val rawDesc = info.description?.content.orEmpty()
        val cleanDesc = runCatching {
            android.text.Html.fromHtml(rawDesc, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
        }.getOrDefault(rawDesc)

        StreamDetails(
            video = video,
            description = cleanDesc,
            subscriberCount = info.uploaderSubscriberCount,
            videoOptions = allVideo,
            audioOptions = audio,
            hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            subtitles = subtitles,
            chapters = chapters,
            relatedVideos = related,
        )
    }

    suspend fun getChannelDetails(channelUrl: String): Triple<ChannelItem, List<VideoItem>, List<PlaylistSummary>> =
        withContext(Dispatchers.IO) {
            val info = ChannelInfo.getInfo(service, channelUrl)
            val channel = ChannelItem(
                id = info.id.ifBlank { channelUrl.hashCode().toUInt().toString(16) },
                url = info.url.ifBlank { channelUrl },
                name = info.name.orEmpty(),
                avatarUrl = info.avatars.bestUrl(),
                subscriberCount = info.subscriberCount,
                videoCount = -1L,
                description = info.description.orEmpty(),
            )

            val tabs: List<ListLinkHandler> = info.tabs.orEmpty()
            val videos = mutableListOf<VideoItem>()
            val playlists = mutableListOf<PlaylistSummary>()

            val videoTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
            if (videoTab != null) {
                runCatching {
                    val tabInfo = ChannelTabInfo.getInfo(service, videoTab)
                    videos += tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
                }
            }

            val playlistTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.PLAYLISTS) }
            if (playlistTab != null) {
                runCatching {
                    val tabInfo = ChannelTabInfo.getInfo(service, playlistTab)
                    playlists += tabInfo.relatedItems.filterIsInstance<PlaylistInfoItem>().map { p ->
                        PlaylistSummary(
                            id = p.url.hashCode().toUInt().toString(16),
                            url = p.url,
                            name = p.name.orEmpty(),
                            thumbnailUrl = p.thumbnails.bestUrl(),
                            streamCount = p.streamCount.coerceAtLeast(0L),
                        )
                    }
                }
            }

            Triple(channel, videos, playlists)
        }

    suspend fun getChannelLatestVideos(channelUrl: String, limit: Int = 6): List<VideoItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val info = ChannelInfo.getInfo(service, channelUrl)
                val videoTab = info.tabs.orEmpty().firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
                    ?: return@runCatching emptyList()
                val tabInfo = ChannelTabInfo.getInfo(service, videoTab)
                tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().take(limit).map { it.toVideoItem() }
            }.getOrDefault(emptyList())
        }

    private fun StreamInfoItem.toVideoItem(): VideoItem = VideoItem(
        id = Formatters.videoIdFromUrl(url),
        url = url,
        title = name.orEmpty(),
        channelName = uploaderName.orEmpty(),
        channelUrl = uploaderUrl.orEmpty(),
        channelAvatarUrl = uploaderAvatars.bestUrl(),
        thumbnailUrl = thumbnails.bestUrl(),
        durationSec = duration.coerceAtLeast(0L),
        viewCount = viewCount,
        uploadedText = textualUploadDate.orEmpty(),
        uploadedTimestamp = uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() ?: 0L,
    )

    private fun ChannelInfoItem.toChannelItem(): ChannelItem = ChannelItem(
        id = url.hashCode().toUInt().toString(16),
        url = url,
        name = name.orEmpty(),
        avatarUrl = thumbnails.bestUrl(),
        subscriberCount = subscriberCount,
        videoCount = streamCount,
        description = description.orEmpty(),
    )

    private fun List<Image>?.bestUrl(): String {
        if (this.isNullOrEmpty()) return ""
        return sortedWith(compareByDescending<Image> { it.width }.thenByDescending { it.height })
            .firstOrNull { !it.url.isNullOrBlank() }?.url.orEmpty()
    }
}
