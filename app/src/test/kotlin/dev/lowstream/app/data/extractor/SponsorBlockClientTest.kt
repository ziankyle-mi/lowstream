package dev.lowstream.app.data.extractor

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockClientTest {
    private val client = SponsorBlockClient(OkHttpClient())

    @Test fun computesExactFourCharSha256HashPrefix() {
        // SHA-256("dQw4w9WgXcQ") = 5f6b0b4e201f... -> prefix "5f6b"
        assertEquals("5f6b", SponsorBlockClient.hashPrefix("dQw4w9WgXcQ"))
        // SHA-256("jNQXAC9IVRw") = 3f0b... (verify deterministic 4 lowercase hex chars)
        val prefix = SponsorBlockClient.hashPrefix("jNQXAC9IVRw")
        assertEquals(4, prefix.length)
        assertTrue(prefix.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test fun validatesVideoIdFormat() {
        assertTrue(SponsorBlockClient.isValidVideoId("dQw4w9WgXcQ"))
        assertTrue(SponsorBlockClient.isValidVideoId("abc_DEF-012"))
        assertFalse(SponsorBlockClient.isValidVideoId(""))
        assertFalse(SponsorBlockClient.isValidVideoId("short"))
        assertFalse(SponsorBlockClient.isValidVideoId("dQw4w9WgXcQ&extra=1"))
        assertFalse(SponsorBlockClient.isValidVideoId("https://youtu.be/dQw4w9WgXcQ"))
    }

    @Test fun filtersHashPrefixResponseLocallyToTargetVideoOnly() {
        val raw = """
            [
              {
                "videoID": "otherVideo1",
                "hash": "7164aaaa",
                "segments": [
                  {"segment": [5.0, 25.0], "category": "sponsor"}
                ]
              },
              {
                "videoID": "dQw4w9WgXcQ",
                "hash": "71645c8a",
                "segments": [
                  {"segment": [120.5, 150.0], "category": "outro"},
                  {"segment": [10.0, 35.25], "category": "sponsor"},
                  {"segment": [50.0, 40.0], "category": "sponsor"},
                  {"segment": [-2.0, 5.0], "category": "intro"}
                ]
              }
            ]
        """.trimIndent()

        val parsed = client.parseHashPrefixResponse(raw, "dQw4w9WgXcQ")
        assertEquals(2, parsed.size)
        assertEquals(10_000L, parsed[0].startMs)
        assertEquals(35_250L, parsed[0].endMs)
        assertEquals("sponsor", parsed[0].category)
        assertEquals(120_500L, parsed[1].startMs)
        assertEquals(150_000L, parsed[1].endMs)
        assertEquals("outro", parsed[1].category)
    }

    @Test fun handlesMissingMatchAndMalformedJsonGracefully() {
        assertTrue(client.parseHashPrefixResponse("""[{"videoID":"otherVideo1","segments":[]}]""", "dQw4w9WgXcQ").isEmpty())
        assertTrue(client.parseHashPrefixResponse("not json", "dQw4w9WgXcQ").isEmpty())
        assertTrue(client.parseHashPrefixResponse("", "dQw4w9WgXcQ").isEmpty())
    }
}
