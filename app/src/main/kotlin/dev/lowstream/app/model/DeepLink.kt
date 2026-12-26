package dev.lowstream.app.model

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

sealed interface DeepLink {
    data class Video(val videoId: String, val url: String, val startMs: Long = 0L) : DeepLink
    data class Playlist(val playlistId: String, val url: String) : DeepLink
    data class Channel(val url: String, val displayHint: String) : DeepLink
}

object DeepLinkParser {
    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
    )
    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val PLAYLIST_ID = Regex("^[A-Za-z0-9_-]{10,64}$")
    private val CHANNEL_ID = Regex("^UC[A-Za-z0-9_-]{22}$")
    private val HANDLE = Regex("^@[A-Za-z0-9._-]{2,60}$")
    private val CUSTOM_PATH = Regex("^[A-Za-z0-9._-]{2,80}$")
    private val TIME_PARTS = Regex("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?$")

    fun parse(raw: String?): DeepLink? {
        if (raw.isNullOrBlank() || raw.length > 2048) return null
        if (raw.any { it.isISOControl() }) return null

        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        if (host !in ALLOWED_HOSTS) return null

        val pathSegments = (uri.rawPath ?: "")
            .split('/')
            .filter { it.isNotBlank() }
            .map { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        val queryParams = parseQuery(uri.rawQuery)

        if (host == "youtu.be") {
            val id = pathSegments.firstOrNull() ?: return null
            if (!VIDEO_ID.matches(id)) return null
            val startMs = parseTimestampMs(queryParams["t"] ?: queryParams["start"])
            return DeepLink.Video(id, "https://www.youtube.com/watch?v=$id", startMs)
        }

        val first = pathSegments.firstOrNull().orEmpty()
        val second = pathSegments.getOrNull(1).orEmpty()

        // /watch?v=...
        if (first.equals("watch", ignoreCase = true)) {
            val id = queryParams["v"]
            if (id != null && VIDEO_ID.matches(id)) {
                val startMs = parseTimestampMs(queryParams["t"] ?: queryParams["start"])
                return DeepLink.Video(id, "https://www.youtube.com/watch?v=$id", startMs)
            }
            val listId = queryParams["list"]
            if (listId != null && PLAYLIST_ID.matches(listId)) {
                return DeepLink.Playlist(listId, "https://www.youtube.com/playlist?list=$listId")
            }
            return null
        }

        // /shorts/{id}, /embed/{id}, /live/{id}
        if (first in setOf("shorts", "embed", "live") && VIDEO_ID.matches(second)) {
            val startMs = parseTimestampMs(queryParams["t"] ?: queryParams["start"])
            return DeepLink.Video(second, "https://www.youtube.com/watch?v=$second", startMs)
        }

        // /playlist?list=...
        if (first.equals("playlist", ignoreCase = true)) {
            val listId = queryParams["list"] ?: return null
            if (!PLAYLIST_ID.matches(listId)) return null
            return DeepLink.Playlist(listId, "https://www.youtube.com/playlist?list=$listId")
        }

        // /channel/UC...
        if (first.equals("channel", ignoreCase = true) && CHANNEL_ID.matches(second)) {
            return DeepLink.Channel("https://www.youtube.com/channel/$second", second)
        }

        // /@handle
        if (HANDLE.matches(first)) {
            return DeepLink.Channel("https://www.youtube.com/$first", first)
        }

        // /c/{name} or /user/{name}
        if (first in setOf("c", "user") && CUSTOM_PATH.matches(second)) {
            return DeepLink.Channel("https://www.youtube.com/$first/$second", second)
        }

        return null
    }

    internal fun parseTimestampMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim().lowercase(Locale.US)
        clean.toLongOrNull()?.let { return (it.coerceAtLeast(0L)) * 1000L }
        val match = TIME_PARTS.matchEntire(clean) ?: return 0L
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        val total = h * 3600L + m * 60L + s
        return if (total > 0L) total * 1000L else 0L
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (part in rawQuery.split('&')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val k = runCatching { URLDecoder.decode(part.substring(0, eq), "UTF-8") }.getOrDefault("")
            val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrDefault("")
            if (k.isNotEmpty()) map[k] = v
        }
        return map
    }
}
