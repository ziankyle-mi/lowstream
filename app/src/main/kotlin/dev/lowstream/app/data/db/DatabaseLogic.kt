package dev.lowstream.app.data.db

import dev.lowstream.app.model.Formatters

internal object DatabaseLogic {
    const val DB_NAME = "lowstream.db"
    const val DB_VERSION = 2

    val TABLES = listOf(
        "subscriptions",
        "history",
        "watch_later",
        "playlists",
        "playlist_items",
        "bookmarks",
        "downloads",
        "not_interested",
    )

    fun computeWatchProgress(positionMs: Long, durationMs: Long): Float =
        if (durationMs > 0L) (positionMs.coerceAtLeast(0L).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    fun normalizePlaylistName(raw: String): String? =
        raw.replace(Regex("\\s+"), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(80)
            .takeIf { it.isNotEmpty() }

    fun defaultBookmarkNote(positionMs: Long, note: String): String {
        val clean = note.replace(Regex("\\s+"), " ").filterNot { it.isISOControl() }.trim().take(200)
        return clean.ifBlank { "Clip at ${Formatters.durationMs(positionMs.coerceAtLeast(0L))}" }
    }
}
