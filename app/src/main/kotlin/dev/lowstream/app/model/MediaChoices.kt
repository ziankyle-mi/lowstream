package dev.lowstream.app.model

data class DownloadSource(val url: String, val extension: String, val label: String)

fun StreamDetails.playableVideos(): List<StreamOption> =
    videoOptions.filter { !it.isVideoOnly || audioOptions.isNotEmpty() }
        .sortedWith(compareByDescending<StreamOption> { it.height }.thenBy { it.isVideoOnly })

fun List<StreamOption>.atQuality(quality: String): StreamOption? {
    val limit = quality.substringBefore('p').toIntOrNull() ?: 1080
    return firstOrNull { it.height <= limit } ?: minByOrNull { it.height }
}

// An offline video must be a self-contained container with both tracks.
fun StreamDetails.downloadSource(audioOnly: Boolean, quality: String): DownloadSource? {
    if (audioOnly) {
        val audio = audioOptions.firstOrNull { it.mimeType in setOf("audio/mp4", "audio/webm", "audio/x-m4a") }
            ?: return null
        val label = if (audio.bitrateKbps > 0) "Audio · ${audio.bitrateKbps} kbps" else "Audio"
        return DownloadSource(audio.url, if (audio.mimeType == "audio/webm") "webm" else "m4a", label)
    }
    val video = playableVideos().filter {
        !it.isVideoOnly && it.mimeType in setOf("video/mp4", "video/webm")
    }.atQuality(quality) ?: return null
    return DownloadSource(video.url, if (video.mimeType == "video/webm") "webm" else "mp4", video.label)
}

fun queueSecondsLeft(queue: List<VideoItem>, currentId: String?, positionMs: Long): Long {
    val index = queue.indexOfFirst { it.id == currentId }
    if (index < 0) return queue.sumOf { it.durationSec }
    return (queue[index].durationSec - positionMs / 1000).coerceAtLeast(0) +
        queue.drop(index + 1).sumOf { it.durationSec }
}
