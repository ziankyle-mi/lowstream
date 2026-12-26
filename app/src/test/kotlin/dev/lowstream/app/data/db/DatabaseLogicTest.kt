package dev.lowstream.app.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseLogicTest {

    @Test fun schemaDefinesAllExpectedTables() {
        assertEquals(2, DatabaseLogic.DB_VERSION)
        assertEquals(
            listOf(
                "subscriptions",
                "history",
                "watch_later",
                "playlists",
                "playlist_items",
                "bookmarks",
                "downloads",
                "not_interested",
            ),
            DatabaseLogic.TABLES,
        )
    }

    @Test fun watchProgressClampsCleanlyAndHandlesZeroDuration() {
        assertEquals(0f, DatabaseLogic.computeWatchProgress(10_000L, 0L), 0.0001f)
        assertEquals(0f, DatabaseLogic.computeWatchProgress(-500L, 60_000L), 0.0001f)
        assertEquals(0.5f, DatabaseLogic.computeWatchProgress(30_000L, 60_000L), 0.0001f)
        assertEquals(1f, DatabaseLogic.computeWatchProgress(90_000L, 60_000L), 0.0001f)
    }

    @Test fun playlistNameNormalizesWhitespaceAndRejectsEmpty() {
        assertNull(DatabaseLogic.normalizePlaylistName("   \t\n "))
        assertEquals("Late Night Essays", DatabaseLogic.normalizePlaylistName("  Late\tNight   Essays \n"))
        assertTrue(DatabaseLogic.normalizePlaylistName("a".repeat(200))!!.length == 80)
    }

    @Test fun bookmarkNoteDefaultsToFormattedTimestamp() {
        assertEquals("Clip at 02:05", DatabaseLogic.defaultBookmarkNote(125_000L, ""))
        assertEquals("Clip at 00:00", DatabaseLogic.defaultBookmarkNote(-100L, "   "))
        assertEquals("Key point", DatabaseLogic.defaultBookmarkNote(125_000L, "  Key point \u0000 "))
    }
}
