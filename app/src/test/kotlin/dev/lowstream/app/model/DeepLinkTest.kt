package dev.lowstream.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {
    private val id1 = "UC" + "a".repeat(22)

    @Test fun deepLinkParsesVideosWithTimestampsChannelsAndPlaylists() {
        assertEquals(
            DeepLink.Video("dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", 90_000L),
            DeepLinkParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s"),
        )
        assertEquals(
            DeepLink.Video("dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", 42_000L),
            DeepLinkParser.parse("https://youtu.be/dQw4w9WgXcQ?t=42"),
        )
        assertEquals(
            DeepLink.Video("dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", 3723_000L),
            DeepLinkParser.parse("https://m.youtube.com/shorts/dQw4w9WgXcQ?t=1h2m3s"),
        )
        assertEquals(
            DeepLink.Video("dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", 0L),
            DeepLinkParser.parse("https://music.youtube.com/live/dQw4w9WgXcQ"),
        )
        assertEquals(
            DeepLink.Channel("https://www.youtube.com/channel/$id1", id1),
            DeepLinkParser.parse("https://www.youtube.com/channel/$id1"),
        )
        assertEquals(
            DeepLink.Channel("https://www.youtube.com/@veritasium", "@veritasium"),
            DeepLinkParser.parse("https://youtube.com/@veritasium"),
        )
        assertEquals(
            DeepLink.Playlist("PL1234567890abcd", "https://www.youtube.com/playlist?list=PL1234567890abcd"),
            DeepLinkParser.parse("https://www.youtube.com/playlist?list=PL1234567890abcd"),
        )
    }

    @Test fun deepLinkRejectsSpoofedHostsAndInvalidSchemes() {
        assertNull(DeepLinkParser.parse(null))
        assertNull(DeepLinkParser.parse(""))
        assertNull(DeepLinkParser.parse("javascript:alert(1)"))
        assertNull(DeepLinkParser.parse("file:///etc/hosts"))
        assertNull(DeepLinkParser.parse("https://youtube.com.evil.com/watch?v=dQw4w9WgXcQ"))
        assertNull(DeepLinkParser.parse("https://www.youtube.com/watch?v=tooShort"))
        assertNull(DeepLinkParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ\nInjected"))
    }
}
