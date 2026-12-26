package dev.lowstream.app.model

import androidx.compose.runtime.Immutable
import java.util.Locale

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class ThemePalette(val label: String) {
    EDITORIAL("Editorial"),
    PURE_VOID("Pure Void"),
    SHINONOME("Shinonome"),
    SUMI("Sumi"),
    KOKE("Koke"),
    AIZOME("Aizome"),
}

enum class ThemeAccent(val label: String) {
    AUTO("Auto"),
    CORAL("Coral"),
    MONO("Mono"),
    LAVENDER("Lavender"),
    AMBER("Amber"),
    SAGE("Sage"),
}

enum class SearchFilter(val label: String) {
    VIDEOS("Videos"),
    CHANNELS("Channels"),
    LONG_FORM("Long-form"),
}

enum class MainTab(val label: String) {
    FEED("home"),
    SEARCH("search"),
    SAVED("saved"),
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
}

@Immutable
data class VideoItem(
    val id: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSec: Long = 0L,
    val viewCount: Long = -1L,
    val uploadedText: String = "",
    val uploadedTimestamp: Long = 0L,
    val watchedProgress: Float = 0f,
    val lastPositionMs: Long = 0L,
)

@Immutable
data class ChannelItem(
    val id: String,
    val url: String,
    val name: String,
    val avatarUrl: String = "",
    val subscriberCount: Long = -1L,
    val videoCount: Long = -1L,
    val description: String = "",
    val hasNew: Boolean = false,
)

@Immutable
data class PlaylistSummary(
    val id: String,
    val url: String,
    val name: String,
    val thumbnailUrl: String = "",
    val streamCount: Long = 0L,
)

@Immutable
data class Chapter(
    val title: String,
    val startMs: Long,
)

@Immutable
data class SponsorSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String,
)

@Immutable
data class StreamOption(
    val label: String,
    val height: Int,
    val url: String,
    val isVideoOnly: Boolean,
    val mimeType: String,
    val codec: String = "",
)

@Immutable
data class AudioOption(
    val bitrateKbps: Int,
    val url: String,
    val mimeType: String,
    val trackId: String? = null,
    val label: String = "",
    val languageCode: String? = null,
    val isOriginal: Boolean = true,
    val isDescriptive: Boolean = false,
) {
    /** Short label for the audio track picker. */
    val displayLabel: String
        get() = when {
            isOriginal && languageCode != null -> "Original · ${languageCode.uppercase(Locale.US)}"
            isOriginal -> "Original"
            label.isNotBlank() -> label
            languageCode != null -> languageCode.uppercase(Locale.US)
            else -> "Dub"
        }
}

@Immutable
data class SubtitleOption(
    val languageCode: String,
    val label: String,
    val url: String,
    val mimeType: String,
)

@Immutable
data class StreamDetails(
    val video: VideoItem,
    val description: String,
    val subscriberCount: Long,
    val videoOptions: List<StreamOption>,
    val audioOptions: List<AudioOption>,
    val hlsUrl: String?,
    val subtitles: List<SubtitleOption>,
    val chapters: List<Chapter>,
    val relatedVideos: List<VideoItem>,
)

@Immutable
data class BookmarkItem(
    val id: Long = 0L,
    val video: VideoItem,
    val positionMs: Long,
    val note: String,
    val createdAt: Long,
)

@Immutable
data class DownloadItem(
    val video: VideoItem,
    val localPath: String,
    val qualityLabel: String,
    val isAudioOnly: Boolean,
    val sizeBytes: Long,
    val progress: Float,
    val status: DownloadStatus,
    val createdAt: Long,
)

@Immutable
data class LocalPlaylist(
    val id: Long,
    val name: String,
    val count: Int,
)

@Immutable
data class DismissedVideo(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val createdAt: Long,
)

@Immutable
data class CommentItem(
    val id: String,
    val author: String,
    val authorUrl: String,
    val authorAvatarUrl: String,
    val text: String,
    val publishedText: String,
    val likeCount: Long = -1L,
    val isPinned: Boolean = false,
    val isHearted: Boolean = false,
    val isUploader: Boolean = false,
    val replyCount: Int = 0,
    val hasReplies: Boolean = false,
)

@Immutable
data class AppPrefs(
    val defaultQuality: String = "1080p",
    val backgroundAudio: Boolean = true,
    val sponsorBlockEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePalette: ThemePalette = ThemePalette.EDITORIAL,
    val themeAccent: ThemeAccent = ThemeAccent.AUTO,
    val playbackSpeed: Float = 1.0f,
)

object Formatters {
    fun duration(sec: Long): String {
        if (sec <= 0L) return "00:00"
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun durationMs(ms: Long): String = duration((ms / 1000L).coerceAtLeast(0L))

    fun spokenDurationMs(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return buildString {
            if (h > 0) append("$h hours ")
            if (m > 0 || h > 0) append("$m minutes ")
            append("$s seconds")
        }
    }

    fun views(count: Long): String = when {
        count < 0L -> ""
        count >= 1_000_000_000L -> String.format(Locale.US, "%.1fB views", count / 1_000_000_000.0)
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM views", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.0fK views", count / 1_000.0)
        else -> "$count views"
    }

    fun countShort(count: Long): String = when {
        count < 0L -> ""
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.0fK", count / 1_000.0)
        else -> "$count"
    }

    fun bytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }

    fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
            else -> (parts[0].take(1) + parts[1].take(1)).uppercase(Locale.US)
        }
    }

    fun speedLabel(speed: Float): String = when (speed) {
        0.5f -> "0.5×"
        1.0f -> "1.0×"
        1.25f -> "1.25×"
        1.5f -> "1.5×"
        2.0f -> "2.0×"
        else -> String.format(Locale.US, "%.2f×", speed).replace(".00", ".0")
    }

    fun videoIdFromUrl(url: String): String {
        val patterns = listOf(
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""/shorts/([A-Za-z0-9_-]{11})"""),
            Regex("""/embed/([A-Za-z0-9_-]{11})"""),
        )
        for (p in patterns) {
            p.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return url.hashCode().toUInt().toString(16)
    }

    fun remainingTotal(videos: List<VideoItem>): String = remainingTime(videos.sumOf { it.durationSec.coerceAtLeast(0L) })

    fun remainingTime(sec: Long): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return if (h > 0) "${h}h ${m}m left" else "${m}m left"
    }
}
