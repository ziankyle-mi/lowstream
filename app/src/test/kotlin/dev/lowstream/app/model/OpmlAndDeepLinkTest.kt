package dev.lowstream.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpmlAndDeepLinkTest {
    private val id1 = "UC" + "a".repeat(22)
    private val id2 = "UC" + "B".repeat(22)

    @Test fun opmlExportImportRoundTripPreservesChannelsAndSpecialCharacters() {
        val original = listOf(
            ChannelItem(id1, "https://www.youtube.com/channel/$id1", "Art & \"Design\" <Lab>"),
            ChannelItem(id2, "https://www.youtube.com/channel/$id2", "Studio 'One'"),
        )
        val xml = subscriptionsOpml(original)
        val parsed = parseSubscriptionsOpml(xml)
        assertEquals(2, parsed.size)
        assertEquals(id1, parsed[0].id)
        assertEquals("Art & \"Design\" <Lab>", parsed[0].name)
        assertEquals("https://www.youtube.com/channel/$id1", parsed[0].url)
        assertEquals(id2, parsed[1].id)
        assertEquals("Studio 'One'", parsed[1].name)
    }

    @Test fun opmlImportDeduplicatesAndSupportsHtmlUrlFallback() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <opml version="1.1">
              <body>
                <outline text="YouTube Subscriptions">
                  <outline text="Channel One" title="Channel One" xmlUrl="https://www.youtube.com/feeds/videos.xml?channel_id=$id1"/>
                  <outline text="Duplicate One" xmlUrl="https://www.youtube.com/feeds/videos.xml?channel_id=$id1"/>
                  <outline text="Html Only" htmlUrl="https://m.youtube.com/channel/$id2"/>
                  <outline text="Evil Feed" xmlUrl="https://evil.example/feeds/videos.xml?channel_id=UC${"z".repeat(22)}"/>
                  <outline text="Bad Scheme" htmlUrl="javascript:alert(1)"/>
                </outline>
              </body>
            </opml>
        """.trimIndent()
        val parsed = parseSubscriptionsOpml(xml)
        assertEquals(listOf(id1, id2), parsed.map { it.id })
        assertEquals(listOf("Channel One", "Html Only"), parsed.map { it.name })
    }

    @Test fun opmlImportRejectsMalformedXmlAndXxePayloads() {
        assertTrue(parseSubscriptionsOpml("").isEmpty())
        assertTrue(parseSubscriptionsOpml("<opml><unclosed>").isEmpty())
        val xxe = """
            <?xml version="1.0"?>
            <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <opml><body><outline title="&xxe;" xmlUrl="https://www.youtube.com/feeds/videos.xml?channel_id=$id1"/></body></opml>
        """.trimIndent()
        assertTrue(parseSubscriptionsOpml(xxe).isEmpty())
    }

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
