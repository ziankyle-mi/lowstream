package dev.lowstream.app.data.extractor

import dev.lowstream.app.model.AudioOption
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.CommentItem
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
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

data class CommentsPage(
    val items: List<CommentItem> = emptyList(),
    val totalCount: Long = -1L,
    val disabled: Boolean = false,
    val next: (suspend () -> CommentsPage)? = null,
    val replyLoaders: Map<String, suspend () -> CommentsPage> = emptyMap(),
) {
    fun append(page: CommentsPage) = CommentsPage(
        items = (items + page.items).distinctBy { it.id },
        totalCount = if (totalCount >= 0L) totalCount else page.totalCount,
        disabled = disabled || page.disabled,
        next = page.next,
        replyLoaders = replyLoaders + page.replyLoaders,
    )
}

class YouTubeExtractor(downloader: OkHttpDownloader) {
    private val initialized = AtomicBoolean(false)
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(3))

    private data class CachedStream(val details: StreamDetails, val cachedAtMs: Long)
    private data class CachedUploads(val videos: List<VideoItem>, val cachedAtMs: Long)
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val inFlightStreams = ConcurrentHashMap<String, CompletableDeferred<StreamDetails>>()
    private val channelUploadsCache = ConcurrentHashMap<String, CachedUploads>()
    private val relatedByChannel = ConcurrentHashMap<String, List<VideoItem>>()
    private val relatedByVideo = ConcurrentHashMap<String, List<VideoItem>>()
    private var discoveryRotateIdx = 0

    init {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(downloader, Localization.DEFAULT, ContentCountry.DEFAULT)
        }
    }

    private val service get() = ServiceList.YouTube

    fun invalidateStreamCache(url: String) {
        val key = Formatters.videoIdFromUrl(url)
        streamCache.remove(key)
    }

    /** Warms stream metadata in the background so tapping a video starts playback immediately. */
    fun prefetchStream(url: String) {
        if (url.isBlank()) return
        val key = Formatters.videoIdFromUrl(url)
        val existing = streamCache[key]
        if (existing != null && System.currentTimeMillis() - existing.cachedAtMs < STREAM_CACHE_TTL_MS) return
        if (inFlightStreams.containsKey(key)) return
        prefetchScope.launch {
            runCatching { getStreamDetails(url) }
        }
    }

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

    suspend fun followingFeed(
        channels: List<ChannelItem>,
        forceRefresh: Boolean = false,
        perChannelLimit: Int = 8,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        if (channels.isEmpty()) return@withContext emptyList()
        val collected = mutableListOf<VideoItem>()
        for (batch in channels.chunked(4)) {
            val pages = coroutineScope {
                batch.map { ch ->
                    async {
                        try {
                            getChannelLatestVideos(ch.url, limit = perChannelLimit, forceRefresh = forceRefresh)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }.awaitAll()
            }
            collected += pages.flatten()
        }
        collected
            .distinctBy { it.id }
            .sortedByDescending { it.uploadedTimestamp }
    }

    suspend fun recommendedFeed(profile: TasteProfile): List<VideoItem> = withContext(Dispatchers.IO) {
        val queries = profile.recommendationQueries(maxQueries = 3)
        if (!profile.isPersonalized || (queries.isEmpty() && profile.followedChannels.isEmpty())) {
            return@withContext feedForCategory("Top")
        }

        // Gather cached real YouTube related videos from followed creators & recently watched videos (0ms cost).
        val cachedRelated = buildList {
            for (ch in profile.followedChannels.take(4)) {
                if (ch.url.isNotBlank()) addAll(relatedByChannel[ch.url.lowercase(Locale.US)].orEmpty())
            }
            for (vidId in profile.watchedIds.take(6)) {
                addAll(relatedByVideo[vidId].orEmpty())
            }
        }.distinctBy { it.id }

        val (personalBuckets, discoveryBucket) = coroutineScope {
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

            // Pull fresh uploads from up to 4 followed creators (or top watched channel if none followed).
            val targetChannels = profile.followedChannels
                .filter { it.url.isNotBlank() }
                .take(4)
                .ifEmpty { profile.channels.filter { it.url.isNotBlank() }.take(1) }

            val channelJobs = targetChannels.mapIndexed { idx, ch ->
                val weight = if (ch.isFollowed) {
                    (0.36 - idx * 0.05).coerceAtLeast(0.18)
                } else {
                    0.22
                }
                async {
                    try {
                        weight to getChannelLatestVideos(ch.url, limit = 5)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        weight to emptyList()
                    }
                }
            }

            // Always fetch a diverse discovery bucket (general Top + a rotating non-overlapping category)
            // so new users and returning users alike never fall into a 1-topic bubble.
            val topDiscoveryJob = async {
                runCatching { feedForCategory("Top") }.getOrDefault(emptyList())
            }
            val diverseCategory = pickDiverseCategory(profile)
            val diverseCategoryJob = async {
                runCatching { feedForCategory(diverseCategory) }.getOrDefault(emptyList())
            }

            val buckets = mutableListOf<Pair<Double, List<VideoItem>>>()
            buckets += queryJobs.awaitAll()
            buckets += channelJobs.awaitAll()
            if (cachedRelated.isNotEmpty()) {
                val relatedWeight = if (profile.followedChannels.isNotEmpty()) 0.40 else 0.28
                buckets += relatedWeight to cachedRelated
            }

            val topItems = topDiscoveryJob.await()
            val catItems = diverseCategoryJob.await()
            // Interleave Top + diverse category so discovery feels varied and fresh.
            val mergedDiscovery = interleave(topItems, catItems)
            buckets to mergedDiscovery
        }

        val ranked = profile.rankRecommendations(
            buckets = personalBuckets,
            limit = 24,
            discoveryBucket = discoveryBucket,
        )
        if (ranked.size >= 8) ranked
        else {
            val fallback = discoveryBucket.ifEmpty { feedForCategory("Top") }
                .filterNot { it.id in profile.watchedIds || it.id in profile.dismissedIds }
            (ranked + fallback).distinctBy { it.id }.take(24)
        }
    }

    private fun pickDiverseCategory(profile: TasteProfile): String {
        val pool = listOf("Essays", "Tech", "Science", "Music", "Film", "Podcasts", "Coding", "Gaming")
        val topTopicKeys = profile.topics.take(3).map { it.key.lowercase(Locale.US) }
        val candidates = pool.filter { cat ->
            val low = cat.lowercase(Locale.US)
            topTopicKeys.none { it.contains(low) || (low == "gaming" && (it.contains("gta") || it.contains("game"))) }
        }.ifEmpty { pool }
        val picked = candidates[discoveryRotateIdx % candidates.size]
        discoveryRotateIdx = (discoveryRotateIdx + 1) % 10_000
        return picked
    }

    private fun interleave(a: List<VideoItem>, b: List<VideoItem>): List<VideoItem> {
        val out = ArrayList<VideoItem>(a.size + b.size)
        val seen = HashSet<String>()
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            a.getOrNull(i)?.let { if (seen.add(it.id)) out.add(it) }
            if (i % 2 == 0) {
                b.getOrNull(i / 2)?.let { if (seen.add(it.id)) out.add(it) }
            }
        }
        return out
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

    suspend fun getStreamDetails(url: String, forceRefresh: Boolean = false): StreamDetails =
        withContext(Dispatchers.IO) {
            val cacheKey = Formatters.videoIdFromUrl(url)
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                streamCache[cacheKey]?.let { entry ->
                    if (now - entry.cachedAtMs < STREAM_CACHE_TTL_MS) {
                        return@withContext entry.details
                    }
                    streamCache.remove(cacheKey)
                }
                inFlightStreams[cacheKey]?.let { existing ->
                    return@withContext existing.await()
                }
            } else {
                streamCache.remove(cacheKey)
            }

            val deferred = CompletableDeferred<StreamDetails>()
            val raced = inFlightStreams.putIfAbsent(cacheKey, deferred)
            if (raced != null && !forceRefresh) {
                return@withContext raced.await()
            }

            try {
                val details = extractStreamDetailsNow(url)
                if (streamCache.size >= MAX_STREAM_CACHE_ENTRIES) {
                    val oldestKey = streamCache.entries.minByOrNull { it.value.cachedAtMs }?.key
                    if (oldestKey != null) streamCache.remove(oldestKey)
                }
                streamCache[cacheKey] = CachedStream(details, System.currentTimeMillis())
                if (details.relatedVideos.isNotEmpty()) {
                    relatedByVideo[details.video.id] = details.relatedVideos.take(12)
                    if (details.video.channelUrl.isNotBlank()) {
                        relatedByChannel[details.video.channelUrl.lowercase(Locale.US)] = details.relatedVideos.take(12)
                    }
                }
                deferred.complete(details)
                details
            } catch (e: Throwable) {
                deferred.completeExceptionally(e)
                throw e
            } finally {
                inFlightStreams.remove(cacheKey, deferred)
            }
        }

    private fun extractStreamDetailsNow(url: String): StreamDetails {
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

        return StreamDetails(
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

    suspend fun getComments(videoUrl: String, channelUrl: String = "", page: Page? = null): CommentsPage =
        withContext(Dispatchers.IO) {
            if (page == null) {
                val info = CommentsInfo.getInfo(service, videoUrl)
                if (info.isCommentsDisabled) {
                    return@withContext CommentsPage(disabled = true, totalCount = 0L)
                }
                val rawItems = info.relatedItems.orEmpty().filterIsInstance<CommentsInfoItem>()
                buildCommentsPage(videoUrl, channelUrl, rawItems, info.commentsCount.toLong(), info.nextPage)
            } else {
                val more = CommentsInfo.getMoreItems(service, videoUrl, page)
                val rawItems = more.items.orEmpty().filterIsInstance<CommentsInfoItem>()
                buildCommentsPage(videoUrl, channelUrl, rawItems, -1L, more.nextPage)
            }
        }

    private suspend fun getCommentReplies(videoUrl: String, channelUrl: String, repliesPage: Page): CommentsPage =
        withContext(Dispatchers.IO) {
            val more = CommentsInfo.getMoreItems(service, videoUrl, repliesPage)
            val rawItems = more.items.orEmpty().filterIsInstance<CommentsInfoItem>()
            buildCommentsPage(videoUrl, channelUrl, rawItems, -1L, more.nextPage)
        }

    private fun buildCommentsPage(
        videoUrl: String,
        channelUrl: String,
        rawItems: List<CommentsInfoItem>,
        totalCount: Long,
        nextPage: Page?,
    ): CommentsPage {
        val loaders = LinkedHashMap<String, suspend () -> CommentsPage>()
        val items = rawItems.mapIndexed { idx, item ->
            val id = item.commentId?.takeIf { it.isNotBlank() }
                ?: "${item.uploaderName.orEmpty()}_${item.textualUploadDate.orEmpty()}_$idx"
            val repliesPage = item.replies
            val hasReplies = Page.isValid(repliesPage) && item.replyCount > 0
            if (hasReplies && repliesPage != null) {
                loaders[id] = { getCommentReplies(videoUrl, channelUrl, repliesPage) }
            }
            val rawText = item.commentText?.content.orEmpty()
            val cleanText = runCatching {
                android.text.Html.fromHtml(rawText, android.text.Html.FROM_HTML_MODE_COMPACT)
                    .toString()
                    .trim()
            }.getOrDefault(rawText.trim())
            val authorUrl = item.uploaderUrl.orEmpty()
            CommentItem(
                id = id,
                author = item.uploaderName.orEmpty().ifBlank { "Anonymous" },
                authorUrl = authorUrl,
                authorAvatarUrl = item.uploaderAvatars.bestUrl(),
                text = cleanText,
                publishedText = item.textualUploadDate.orEmpty(),
                likeCount = item.likeCount.toLong(),
                isPinned = item.isPinned,
                isHearted = item.isHeartedByUploader,
                isUploader = channelUrl.isNotBlank() && authorUrl.equals(channelUrl, ignoreCase = true),
                replyCount = item.replyCount.coerceAtLeast(0),
                hasReplies = hasReplies,
            )
        }.distinctBy { it.id }

        return CommentsPage(
            items = items,
            totalCount = totalCount,
            disabled = false,
            next = if (Page.isValid(nextPage)) suspend { getComments(videoUrl, channelUrl, nextPage) } else null,
            replyLoaders = loaders,
        )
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

    suspend fun getChannelLatestVideos(
        channelUrl: String,
        limit: Int = 6,
        forceRefresh: Boolean = false,
    ): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val key = channelUrl.lowercase(Locale.US)
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                channelUploadsCache[key]?.let { cached ->
                    if (now - cached.cachedAtMs < CHANNEL_UPLOADS_CACHE_TTL_MS && cached.videos.size >= limit) {
                        return@withContext cached.videos.take(limit)
                    }
                }
            }
            val info = ChannelInfo.getInfo(service, channelUrl)
            val videoTab = info.tabs.orEmpty().firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
                ?: return@withContext emptyList()
            val tabInfo = ChannelTabInfo.getInfo(service, videoTab)
            val videos = tabInfo.relatedItems.filterIsInstance<StreamInfoItem>()
                .take(maxOf(limit, 12))
                .map { it.toVideoItem() }
            if (channelUploadsCache.size >= MAX_CHANNEL_CACHE_ENTRIES) {
                val oldestKey = channelUploadsCache.entries.minByOrNull { it.value.cachedAtMs }?.key
                if (oldestKey != null) channelUploadsCache.remove(oldestKey)
            }
            channelUploadsCache[key] = CachedUploads(videos, System.currentTimeMillis())
            videos.take(limit)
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

    companion object {
        private const val STREAM_CACHE_TTL_MS = 45L * 60L * 1000L
        private const val MAX_STREAM_CACHE_ENTRIES = 32
        private const val CHANNEL_UPLOADS_CACHE_TTL_MS = 10L * 60L * 1000L
        private const val MAX_CHANNEL_CACHE_ENTRIES = 40
    }
}
