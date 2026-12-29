package dev.lowstream.app.model

import androidx.media3.common.PlaybackException
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

class PlaybackFallbackTest {
    private val video = VideoItem("vid12345678", "https://youtube.com/watch?v=vid12345678", "Video", "Channel", "https://youtube.com/@c", durationSec = 180L)
    private val hdVideoOnly = StreamOption("1080p", 1080, "https://cdn/v1080.mp4", isVideoOnly = true, mimeType = "video/mp4", codec = "avc1.640028")
    private val muxed360 = StreamOption("360p", 360, "https://cdn/m360.mp4", isVideoOnly = false, mimeType = "video/mp4", codec = "avc1.42001E")
    private val origMp4 = AudioOption(128, "https://cdn/a128.m4a", "audio/mp4", trackId = "en.orig", label = "English (Original)", languageCode = "en", isOriginal = true)
    private val origWebm = AudioOption(160, "https://cdn/a160.webm", "audio/webm", trackId = "en.orig", label = "English (Original)", languageCode = "en", isOriginal = true)
    private val esDub = AudioOption(256, "https://cdn/es.m4a", "audio/mp4", trackId = "es.dub", label = "Spanish (Dubbed)", languageCode = "es", isOriginal = false)

    private val details = StreamDetails(
        video = video,
        description = "",
        subscriberCount = 1000L,
        videoOptions = listOf(hdVideoOnly, muxed360),
        audioOptions = listOf(esDub, origMp4, origWebm),
        hlsUrl = "https://cdn/master.m3u8",
        subtitles = emptyList(),
        chapters = emptyList(),
        relatedVideos = emptyList(),
    )

    @Test fun videoFallbackOrderIsMergedThenHlsPinnedThenBestMuxed() {
        val attempts = details.playbackAttempts(quality = "1080p", audioOnly = false)
        assertEquals(3, attempts.size)

        val first = attempts[0] as StreamAttempt.Merged
        assertEquals("https://cdn/v1080.mp4", first.video.url)
        assertEquals("https://cdn/a160.webm", first.audio.url)
        assertTrue(first.audio.isOriginal)

        val second = attempts[1] as StreamAttempt.Hls
        assertEquals("https://cdn/master.m3u8", second.url)
        assertEquals("en", second.preferredLanguage)

        val third = attempts[2] as StreamAttempt.Progressive
        assertEquals("https://cdn/m360.mp4", third.video.url)
    }

    @Test fun selectedDubPinsHlsFallbackToRequestedLanguage() {
        val attempts = details.playbackAttempts(quality = "1080p", audioOnly = false, requestedAudio = esDub)
        val merged = attempts[0] as StreamAttempt.Merged
        assertEquals("es", merged.audio.languageCode)
        val hls = attempts[1] as StreamAttempt.Hls
        assertEquals("es", hls.preferredLanguage)
    }

    @Test fun audioModeFallsBackToAlternateBitrateThenHlsThenMuxed() {
        val attempts = details.playbackAttempts(quality = "1080p", audioOnly = true)
        assertEquals(4, attempts.size)
        assertEquals("https://cdn/a160.webm", (attempts[0] as StreamAttempt.Audio).audio.url)
        assertEquals("https://cdn/a128.m4a", (attempts[1] as StreamAttempt.Audio).audio.url)
        assertEquals("https://cdn/master.m3u8", (attempts[2] as StreamAttempt.Hls).url)
        assertEquals("https://cdn/m360.mp4", (attempts[3] as StreamAttempt.Progressive).video.url)
    }

    @Test fun noDuplicatesWhenPrimaryIsAlreadyMuxed() {
        val muxedOnly = details.copy(videoOptions = listOf(muxed360), audioOptions = emptyList())
        val attempts = muxedOnly.playbackAttempts(quality = "360p", audioOnly = false)
        assertEquals(2, attempts.size)
        assertTrue(attempts[0] is StreamAttempt.Progressive)
        assertTrue(attempts[1] is StreamAttempt.Hls)
    }

    @Test fun classifiesExtractorAndNetworkAndHttpErrorsAccurately() {
        val offline = classifyPlaybackError(IOException("no route"), isOnline = false)
        assertEquals("You’re offline", offline.title)
        assertTrue(offline.canRetry)

        val age = classifyPlaybackError(AgeRestrictedContentException("sign in"), isOnline = true)
        assertEquals("Age-restricted video", age.title)
        assertFalse(age.canRetry)

        val geo = classifyPlaybackError(GeographicRestrictionException("blocked"), isOnline = true)
        assertEquals("Unavailable in this region", geo.title)
        assertFalse(geo.canRetry)

        val priv = classifyPlaybackError(PrivateContentException("private"), isOnline = true)
        assertEquals("Video unavailable", priv.title)
        assertFalse(priv.canRetry)

        val terminated = classifyPlaybackError(AccountTerminatedException("terminated"), isOnline = true)
        assertFalse(terminated.canRetry)

        val paid = classifyPlaybackError(PaidContentException("members only"), isOnline = true)
        assertEquals("Members-only video", paid.title)
        assertFalse(paid.canRetry)

        val captcha = classifyPlaybackError(ReCaptchaException("429", "https://youtube.com"), isOnline = true)
        assertEquals("Temporarily rate-limited", captcha.title)
        assertTrue(captcha.canRetry)

        val unavailable = classifyPlaybackError(ContentNotAvailableException("removed"), isOnline = true)
        assertEquals("Video unavailable", unavailable.title)
        assertTrue(unavailable.canRetry)

        val errBadHttp = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        assertEquals("Stream link expired", errBadHttp.title)
        assertTrue(errBadHttp.canRetry)

        val err403 = classifyHttpStatus(403)
        assertEquals("Stream link expired", err403.title)
        assertTrue(err403.message.contains("403"))
        assertTrue(err403.canRetry)

        val err429 = classifyHttpStatus(429)
        assertEquals("Temporarily rate-limited", err429.title)
        assertTrue(err429.canRetry)

        val decoderErr = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        assertEquals("Format unsupported", decoderErr.title)
        assertTrue(decoderErr.canRetry)

        val netTimeout = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
        assertEquals("Connection interrupted", netTimeout.title)
        assertTrue(netTimeout.canRetry)

        val timeout = classifyPlaybackError(SocketTimeoutException("timed out"), isOnline = true)
        assertEquals("Connection interrupted", timeout.title)
        assertTrue(timeout.canRetry)
    }

    @Test fun prefersHardwareFriendlyAvc1OverVp9AndAv1AtSameResolution() {
        val av1 = StreamOption("1080p", 1080, "https://cdn/av1.mp4", true, "video/mp4", codec = "av01.0.08M.08")
        val vp9 = StreamOption("1080p", 1080, "https://cdn/vp9.webm", true, "video/webm", codec = "vp9")
        val avc = StreamOption("1080p", 1080, "https://cdn/avc.mp4", true, "video/mp4", codec = "avc1.640028")
        val codecDetails = details.copy(videoOptions = listOf(av1, vp9, avc))
        val ordered = codecDetails.playableVideos(preferVideoOnly = true)
        assertEquals("https://cdn/avc.mp4", ordered[0].url)
        assertEquals("https://cdn/vp9.webm", ordered[1].url)
        assertEquals("https://cdn/av1.mp4", ordered[2].url)
    }

    @Test fun autoQualityPrefersAdaptiveHlsAndDropsTo720pOnMeteredWithoutHls() {
        val hd720 = StreamOption("720p", 720, "https://cdn/v720.mp4", true, "video/mp4", codec = "avc1.64001F")
        val withHls = details.copy(videoOptions = listOf(hdVideoOnly, hd720, muxed360))
        val autoAttempts = withHls.playbackAttempts(quality = "Auto", audioOnly = false)
        assertTrue("Expected adaptive HLS first in Auto mode", autoAttempts[0] is StreamAttempt.Hls)

        val noHls = withHls.copy(hlsUrl = null)
        val meteredAttempts = noHls.playbackAttempts(quality = "Auto", audioOnly = false, isMetered = true)
        val unmeteredAttempts = noHls.playbackAttempts(quality = "Auto", audioOnly = false, isMetered = false)
        assertEquals("720p", (meteredAttempts[0] as StreamAttempt.Merged).video.label)
        assertEquals("1080p", (unmeteredAttempts[0] as StreamAttempt.Merged).video.label)
    }
}
