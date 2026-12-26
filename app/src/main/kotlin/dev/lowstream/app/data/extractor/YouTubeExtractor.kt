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
import dev.lowstream.app.model.TasteProfile
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.audioTracks
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class Results(
    val videos: List<VideoItem> = emptyList(),
    val channels: List<ChannelItem> = emptyList(),
    val next: (suspend () -> Results)? = null,
) {
    fun append(page: Results) = Results(
        (videos + page.videos).distinctBy { it.id },
        (channels + page.channels).distinctBy { it.url },
        page.next,
    )
}

class YouTubeExtractor(downloader: OkHttpDownloader) {
    private val initialized = AtomicBoolean(false)

    init {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(downloader, Localization.DEFAULT, ContentCountry.DEFAULT)
        }
    }

    private val service get() = ServiceList.YouTube

    suspend fun search(query: String, filter: SearchFilter, page: Page? = null): Results =
        withContext(Dispatchers.IO) {
            val type = if (filter == SearchFilter.CHANNELS) "channels" else "videos"
            val handler = service.searchQHFactory.fromQuery(query.trim(), listOf(type), "")
            val (items, next) = if (page == null) {
                val info = SearchInfo.getInfo(service, handler)
                info.relatedItems to info.nextPage
            } else {
                val info = SearchInfo.getMoreItems(service, handler, page)
                info.items to info.nextPage
            }
            Results(
                videos = items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
                    .filter { filter != SearchFilter.LONG_FORM || it.durationSec >= 900L }.distinctBy { it.id },
                channels = items.filterIsInstance<ChannelInfoItem>().map { it.toChannelItem() }.distinctBy { it.url },
                next = if (Page.isValid(next)) suspend { search(query, filter, next) } else null,
            )
        }

    suspend fun playlist(url: String, page: Page? = null): Results = withContext(Dispatchers.IO) {
        val (items, next) = if (page == null) {
            val info = PlaylistInfo.getInfo(service, url)
            info.relatedItems to info.nextPage
        } else {
            val info = PlaylistInfo.getMoreItems(service, url, page)
            info.items to info.nextPage
        }
        Results(items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }.distinctBy { it.id },
            next = if (Page.isValid(next)) suspend { playlist(url, next) } else null)
    }

    private suspend fun channelVideos(tab: ListLinkHandler, page: Page? = null): Results =
        withContext(Dispatchers.IO) {
            val (items, next) = if (page == null) {
                val info = ChannelTabInfo.getInfo(service, tab)
                info.relatedItems to info.nextPage
            } else {
                val info = ChannelTabInfo.getMoreItems(service, tab, page)
                info.items to info.nextPage
            }
            Results(items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }.distinctBy { it.id },
                next = if (Page.isValid(next)) suspend { channelVideos(tab, next) } else null)
        }

    suspend fun recommendedFeed(profile: TasteProfile): List<VideoItem> = withContext(Dispatchers.IO) {
        val queries = profile.recommendationQueries(maxQueries = 3)
        if (queries.isEmpty()) return@withContext feedForCategory("Top")

        val buckets = coroutineScope {
            val queryJobs = queries.map { rq ->
                async {
                    try {
                        rq.weight to searchVideosOnly(rq.query)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        rq.weight to emptyList()
                    }
                }
            }
            val topChannel = profile.channels.firstOrNull { it.url.isNotBlank() }
            val channelJob = topChannel?.let { ch ->
                async {
                    try {
                        0.28 to getChannelLatestVideos(ch.url, limit = 8)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        0.28 to emptyList()
                    }
                }
            }
            queryJobs.awaitAll() + listOfNotNull(channelJob?.await())
        }

        val ranked = profile.rankRecommendations(buckets, limit = 24)
        if (ranked.size >= 6) ranked
        else {
            val fallback = feedForCategory("Top").filterNot { it.id in profile.watchedIds }
            (ranked + fallback).distinctBy { it.id }
        }
    }

    suspend fun feedForCategory(category: String): List<VideoItem> = withContext(Dispatchers.IO) {
        if (category.equals("Top", ignoreCase = true)) {
            return@withContext runCatching {
                val kiosk = service.kioskList.defaultKioskExtractor
                kiosk.fetchPage()
                val items = kiosk.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem() }
                    .filter { it.durationSec >= 120L }
                if (items.size >= 5) items else searchVideosOnly("popular videos this week")
            }.getOrElse {
                searchVideosOnly("popular videos this week")
            }
        }
        val q = when (category) {
            "Podcasts" -> "podcast full episode"
            "Essays" -> "video essay"
            "Coding" -> "programming coding tutorial"
            "Music" -> "official music video"
            "Gaming" -> "gaming"
            "Tech" -> "tech review"
            "Science" -> "science explained"
            "Film" -> "film analysis movie review"
            else -> category
        }
        searchVideosOnly(q)
    }

    private suspend fun searchVideosOnly(query: String): List<VideoItem> =
        search(query, SearchFilter.VIDEOS).videos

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
                    codec = s.codec.orEmpty(),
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
                    codec = s.codec.orEmpty(),
                )
            }
        val allVideo = (muxed + videoOnly)
            .sortedWith(compareByDescending<StreamOption> { !it.isVideoOnly }.thenByDescending { it.height })

        val mappedAudio = info.audioStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .map { it.toAudioOption() }
        // When xtags are absent, YouTube still lists the original audio first in adaptiveFormats.
        val audio = if (mappedAudio.none { it.isOriginal } && mappedAudio.size > 1) {
            val first = mappedAudio.first()
            mappedAudio.map { if (it.trackId == first.trackId) it.copy(isOriginal = true) else it }
        } else mappedAudio
        val sortedAudio = audio.audioTracks()

        val subs = info.subtitles.orEmpty()
            .filter { !it.content.isNullOrBlank() && it.format?.mimeType in setOf("application/ttml+xml", "text/vtt") }
            .distinctBy { it.languageTag }
            .map { sub ->
                SubtitleOption(
                    languageCode = sub.languageTag.orEmpty(),
                    label = sub.displayLanguageName.ifBlank { sub.languageTag.orEmpty() },
                    url = sub.content,
                    mimeType = sub.format?.mimeType.orEmpty(),
                )
            }
            .sortedWith(compareBy<SubtitleOption> { it.languageCode != sortedAudio.firstOrNull()?.languageCode }
                .thenBy { it.languageCode != "en" }.thenBy { it.label })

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
            audioOptions = sortedAudio,
            hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            subtitles = subs,
            chapters = chapters,
            relatedVideos = related,
        )
    }

    suspend fun channelId(url: String): String = withContext(Dispatchers.IO) {
        ChannelInfo.getInfo(service, url).id
    }

    suspend fun getChannelDetails(channelUrl: String): Triple<ChannelItem, Results, List<PlaylistSummary>> =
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

            val playlists = mutableListOf<PlaylistSummary>()

            val videoTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
            val videos = if (videoTab == null) Results() else channelVideos(videoTab)

            val playlistTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.PLAYLISTS) }
            if (playlistTab != null) {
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

            Triple(channel, videos, playlists)
        }

    suspend fun getChannelLatestVideos(channelUrl: String, limit: Int = 6): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val info = ChannelInfo.getInfo(service, channelUrl)
            val videoTab = info.tabs.orEmpty().firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
                ?: return@withContext emptyList()
            val tabInfo = ChannelTabInfo.getInfo(service, videoTab)
            tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().take(limit).map { it.toVideoItem() }
        }

    private fun AudioStream.toAudioOption(): AudioOption {
        val trackId = audioTrackId?.takeIf { it.isNotBlank() }
        val locale = audioLocale ?: trackId?.substringBefore('.')?.let { tag ->
            runCatching { Locale.forLanguageTag(tag) }.getOrNull()?.takeIf { it.language.isNotBlank() }
        }
        val type = audioTrackType
        val name = audioTrackName.orEmpty()
        // YouTube sends original + dubbed audio in adaptiveFormats; picking purely by bitrate
        // can silently select a higher-bitrate Spanish dub for an English video.
        val isDubbed = type == AudioTrackType.DUBBED ||
            name.contains("dub", ignoreCase = true) ||
            name.contains("auto-dubbed", ignoreCase = true)
        val isDescriptive = type == AudioTrackType.DESCRIPTIVE || labelContainsDescriptive(name)
        val original = type == AudioTrackType.ORIGINAL ||
            name.contains("original", ignoreCase = true) ||
            (type == null && !isDubbed && !isDescriptive && (trackId == null || locale == null))
        return AudioOption(
            bitrateKbps = averageBitrate.coerceAtLeast(0),
            url = content.orEmpty(),
            mimeType = format?.mimeType.orEmpty(),
            trackId = trackId,
            label = name,
            languageCode = locale?.language?.lowercase(Locale.US),
            isOriginal = original,
            isDescriptive = isDescriptive,
        )
    }

    private fun labelContainsDescriptive(name: String?): Boolean =
        name?.contains("descriptive", ignoreCase = true) == true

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
