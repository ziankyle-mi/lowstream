package dev.lowstream.app.model

import java.time.LocalDate
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class MediaChoicesTest {
    private val video = VideoItem("a", "watch", "Video", "Channel", "channel", durationSec = 120L)
    private val muxed = StreamOption("360p", 360, "low", false, "video/mp4")
    private val silent = StreamOption("1080p60", 1080, "hd", true, "video/mp4")
    private val audio = AudioOption(160, "audio", "audio/webm")
    private val details = StreamDetails(video, "", 0, listOf(silent, muxed), listOf(audio),
        null, emptyList(), emptyList(), emptyList())

    @Test fun downloadNeverSubstitutesAudioOrSilentVideo() {
        assertNull(details.copy(videoOptions = listOf(silent)).downloadSource(false, "1080p"))
        assertNull(details.copy(videoOptions = emptyList()).downloadSource(false, "720p"))
        assertNull(details.copy(audioOptions = emptyList()).downloadSource(true, "720p"))
        assertNull(details.copy(videoOptions = listOf(silent), audioOptions = emptyList()).downloadSource(false, "1080p"))
    }

    @Test fun downloadUsesActualResolutionAndContainer() {
        assertEquals(DownloadSource("low", "mp4", "360p"), details.downloadSource(false, "1080p"))
        assertEquals(DownloadSource("audio", "webm", "Audio · 160 kbps"), details.downloadSource(true, "1080p"))
        assertEquals("m4a", details.copy(audioOptions = listOf(audio.copy(mimeType = "audio/mp4")))
            .downloadSource(true, "720p")?.extension)
    }

    @Test fun downloadPairsHdVideoAndOriginalAudioForLocalMuxingWithMuxedFallback() {
        val avc1080 = StreamOption("1080p", 1080, "hd-avc", true, "video/mp4", codec = "avc1.640028")
        val av1_1080 = StreamOption("1080p", 1080, "hd-av1", true, "video/mp4", codec = "av01.0.08M.08")
        val origAac = AudioOption(128, "orig-aac", "audio/mp4", trackId = "en-orig", languageCode = "en", isOriginal = true)
        val dubAac = AudioOption(256, "dub-aac", "audio/mp4", trackId = "es-dub", languageCode = "es", isOriginal = false)
        val hdDetails = details.copy(
            videoOptions = listOf(av1_1080, avc1080, muxed),
            audioOptions = listOf(dubAac, origAac),
        )
        val picked = hdDetails.downloadSource(audioOnly = false, quality = "1080p")
        assertNotNull(picked)
        assertTrue(picked!!.requiresMuxing)
        assertEquals("hd-avc", picked.url)
        assertEquals("orig-aac", picked.audioUrl)
        assertEquals("mp4", picked.extension)
        assertEquals("1080p", picked.label)
        assertEquals(DownloadSource("low", "mp4", "360p"), picked.fallback)

        // When requesting 360p and muxed 360p already exists, no muxing needed.
        val lowPicked = hdDetails.downloadSource(audioOnly = false, quality = "360p")
        assertEquals(DownloadSource("low", "mp4", "360p"), lowPicked)
    }

    @Test fun playbackRespectsQualityAndAvailableAudio() {
        assertEquals(silent, details.playableVideos().atQuality("1080p60"))
        assertEquals(muxed, details.playableVideos().atQuality("720p"))
        assertEquals(muxed, details.copy(audioOptions = emptyList()).playableVideos().atQuality("1080p"))
        assertNull(details.copy(videoOptions = emptyList()).playableVideos().atQuality("1080p"))
    }

    @Test fun prefersCombinedTracksWhenResolutionsMatch() {
        val hd = muxed.copy(height = 1080, label = "1080p")
        assertEquals(hd, details.copy(videoOptions = listOf(silent, hd)).playableVideos().atQuality("1080p"))
    }

    @Test fun queueExcludesPastVideosAndElapsedTime() {
        val queue = listOf(video, video.copy(id = "b"), video.copy(id = "c"))
        assertEquals(210L, queueSecondsLeft(queue, "b", 30_000L))
        assertEquals(0L, queueSecondsLeft(queue, "c", 150_000L))
        assertEquals(0L, queueSecondsLeft(emptyList(), null, 0L))
    }

    @Test fun datesUseLocalCalendarBoundaries() {
        val zone = ZoneId.of("Asia/Manila")
        val today = LocalDate.of(2026, 12, 23)
        val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals("Today", video.copy(uploadedTimestamp = midnight).uploadGroup(today, zone))
        assertEquals("Past week", video.copy(uploadedTimestamp = midnight - 1).uploadGroup(today, zone))
        assertEquals("Earlier", video.copy(uploadedTimestamp = midnight - 8 * 86_400_000L).uploadGroup(today, zone))
        assertEquals("Earlier", video.uploadGroup(today, zone))
    }

    @Test fun opmlContainsEscapedTitleAndRealFeed() {
        val id = "UC" + "x".repeat(22)
        val channel = ChannelItem("local", "https://www.youtube.com/channel/$id", "Art & \"Music\" <live>")
        val xml = subscriptionsOpml(listOf(channel))
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        val outline = doc.getElementsByTagName("outline").item(0).attributes
        assertEquals(channel.name, outline.getNamedItem("title").nodeValue)
        assertEquals("https://www.youtube.com/feeds/videos.xml?channel_id=$id", outline.getNamedItem("xmlUrl").nodeValue)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnresolvedHandlesInFeedUrls() {
        subscriptionsOpml(listOf(ChannelItem("local", "https://www.youtube.com/@name", "name")))
    }
}
