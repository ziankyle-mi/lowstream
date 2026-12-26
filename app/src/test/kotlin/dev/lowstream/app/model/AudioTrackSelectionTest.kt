package dev.lowstream.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioTrackSelectionTest {
    private val video = VideoItem("a", "watch", "Video", "Channel", "channel", durationSec = 120L)
    private val originalEn = AudioOption(
        bitrateKbps = 128, url = "original-en", mimeType = "audio/mp4",
        trackId = "en-original", label = "English (Original)", languageCode = "en", isOriginal = true,
    )
    private val spanishDub = AudioOption(
        bitrateKbps = 256, url = "spanish-dub", mimeType = "audio/mp4",
        trackId = "es-dubbed", label = "Spanish (Dubbed)", languageCode = "es", isOriginal = false,
    )
    private val descriptive = AudioOption(
        bitrateKbps = 192, url = "descriptive", mimeType = "audio/mp4",
        trackId = "en-descriptive", label = "English (Descriptive)", languageCode = "en",
        isOriginal = false, isDescriptive = true,
    )

    @Test fun prefersOriginalOverHigherBitrateDub() {
        val options = listOf(spanishDub, descriptive, originalEn, originalEn.copy(bitrateKbps = 96))
        val tracks = options.audioTracks()
        assertEquals("original-en", tracks.first().url)
        assertEquals(3, tracks.size)
    }

    @Test fun originalLanguagePinsHlsAudioSelection() {
        val details = StreamDetails(
            video, "", 0, emptyList(), listOf(spanishDub, originalEn),
            "https://hls", emptyList(), emptyList(), emptyList(),
        )
        assertEquals("en", details.originalAudioLanguage())
    }

    @Test fun noLanguageDoesNotForceDeviceLocale() {
        val details = StreamDetails(
            video, "", 0, emptyList(), listOf(AudioOption(128, "plain", "audio/mp4")),
            "https://hls", emptyList(), emptyList(), emptyList(),
        )
        assertEquals("", details.originalAudioLanguage())
    }

    @Test fun trackLabelsAreReadable() {
        assertEquals("Original · EN", originalEn.displayLabel)
        assertEquals("Spanish (Dubbed)", spanishDub.displayLabel)
    }

    @Test fun singleLanguageBitratesCollapseToOneTrack() {
        val options = listOf(
            AudioOption(bitrateKbps = 48, url = "low", mimeType = "audio/mp4"),
            AudioOption(bitrateKbps = 128, url = "mid", mimeType = "audio/mp4"),
            AudioOption(bitrateKbps = 160, url = "high", mimeType = "audio/webm"),
        )
        val tracks = options.audioTracks()
        assertEquals(1, tracks.size)
        assertEquals("high", tracks.first().url)
    }

    @Test fun preferVideoOnlyWhenMultipleAudioTracksExist() {
        val muxed720 = StreamOption("720p", 720, "muxed", isVideoOnly = false, mimeType = "video/mp4")
        val videoOnly720 = StreamOption("720p", 720, "vo", isVideoOnly = true, mimeType = "video/mp4")
        val details = StreamDetails(
            video, "", 0, listOf(muxed720, videoOnly720), listOf(originalEn, spanishDub),
            null, emptyList(), emptyList(), emptyList(),
        )
        assertEquals("vo", details.playableVideos(preferVideoOnly = true).atQuality("720p")?.url)
        assertEquals("muxed", details.playableVideos(preferVideoOnly = false).atQuality("720p")?.url)
    }
}
