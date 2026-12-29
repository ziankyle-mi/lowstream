package dev.lowstream.app.model

data class DownloadSource(
    val url: String,
    val extension: String,
    val label: String,
    val audioUrl: String? = null,
    val fallback: DownloadSource? = null,
) {
    val requiresMuxing: Boolean get() = !audioUrl.isNullOrBlank()
}

sealed interface StreamAttempt {
    val qualityLabel: String
    val bitrateKbps: Int

    data class Merged(
        val video: StreamOption,
        val audio: AudioOption,
    ) : StreamAttempt {
        override val qualityLabel: String get() = video.label
        override val bitrateKbps: Int get() = audio.bitrateKbps
    }

    data class Progressive(
        val video: StreamOption,
    ) : StreamAttempt {
        override val qualityLabel: String get() = video.label
        override val bitrateKbps: Int get() = 0
    }

    data class Hls(
        val url: String,
        val preferredLanguage: String,
    ) : StreamAttempt {
        override val qualityLabel: String get() = "Auto"
        override val bitrateKbps: Int get() = 0
    }

    data class Audio(
        val audio: AudioOption,
    ) : StreamAttempt {
        override val qualityLabel: String get() = "Audio"
        override val bitrateKbps: Int get() = audio.bitrateKbps
    }
}

/** One entry per distinct audio track (collapsing bitrates of the same track), ordered originals first. */
fun List<AudioOption>.audioTracks(): List<AudioOption> =
    sortedWith(
        compareByDescending<AudioOption> { it.isOriginal }
            .thenBy { it.isDescriptive }
            .thenByDescending { it.bitrateKbps },
    ).distinctBy { option ->
        option.trackId?.takeIf { it.isNotBlank() }
            ?: "${option.isOriginal}:${option.isDescriptive}:${option.languageCode.orEmpty()}:${option.label}"
    }

/** Language of the video's original audio, used to avoid locale-picked dubs in HLS. */
fun StreamDetails.originalAudioLanguage(): String =
    audioOptions.audioTracks().firstOrNull { it.isOriginal }?.languageCode.orEmpty()

fun StreamDetails.playableVideos(preferVideoOnly: Boolean = false): List<StreamOption> =
    videoOptions.filter { !it.isVideoOnly || audioOptions.isNotEmpty() }
        .sortedWith(
            compareByDescending<StreamOption> { it.height }
                .thenBy { if (preferVideoOnly) !it.isVideoOnly else it.isVideoOnly }
                .thenByDescending { hardwareCodecRank(it.codec) },
        )

private fun hardwareCodecRank(codec: String): Int = when {
    codec.startsWith("avc1", ignoreCase = true) -> 3
    codec.startsWith("vp9", ignoreCase = true) || codec.startsWith("vp09", ignoreCase = true) -> 2
    codec.isBlank() -> 1
    isAv1Codec(codec) -> 0
    else -> 1
}

fun List<StreamOption>.atQuality(quality: String, isMetered: Boolean = false): StreamOption? {
    val limit = if (quality.equals("Auto", ignoreCase = true)) {
        if (isMetered) 720 else 1080
    } else {
        quality.substringBefore('p').toIntOrNull() ?: 1080
    }
    return firstOrNull { it.height <= limit } ?: minByOrNull { it.height }
}

/**
 * Builds an ordered fallback chain for playback resilience:
 * - Video mode ("Auto"): Adaptive HLS (when available) -> hardware-preferred Merged/Progressive -> Best muxed
 * - Video mode (explicit quality): Primary (Merged or Progressive) -> HLS -> Best muxed
 * - Audio mode: Selected track -> alternate container/bitrate of same track -> HLS -> Best muxed
 */
fun StreamDetails.playbackAttempts(
    quality: String,
    audioOnly: Boolean,
    requestedAudio: AudioOption? = null,
    isMetered: Boolean = false,
): List<StreamAttempt> {
    val tracks = audioOptions.audioTracks()
    val audio = requestedAudio ?: tracks.firstOrNull()
    val preferredLang = audio?.languageCode?.takeIf { it.isNotBlank() } ?: originalAudioLanguage()
    val attempts = mutableListOf<StreamAttempt>()
    val seenUrls = HashSet<String>()

    fun addIfNew(url: String, attempt: StreamAttempt) {
        if (url.isNotBlank() && seenUrls.add(url)) {
            attempts.add(attempt)
        }
    }

    if (audioOnly) {
        if (audio != null) {
            addIfNew(audio.url, StreamAttempt.Audio(audio))
            // Alternate bitrate/container of the same logical audio track (e.g. mp4 vs webm)
            val altAudios = audioOptions
                .filter { it.url != audio.url && sameLogicalTrack(it, audio) }
                .sortedByDescending { it.bitrateKbps }
            altAudios.forEach { alt -> addIfNew(alt.url, StreamAttempt.Audio(alt)) }
        }
        hlsUrl?.takeIf { it.isNotBlank() }?.let { addIfNew(it, StreamAttempt.Hls(it, preferredLang)) }
        val muxed = videoOptions.filter { !it.isVideoOnly }.maxByOrNull { it.height }
        if (muxed != null) addIfNew(muxed.url, StreamAttempt.Progressive(muxed))
        return attempts
    }

    val isAuto = quality.equals("Auto", ignoreCase = true)
    if (isAuto && requestedAudio == null) {
        hlsUrl?.takeIf { it.isNotBlank() }?.let { hls ->
            addIfNew(hls, StreamAttempt.Hls(hls, preferredLang))
        }
    }

    val needCustomAudio = audio != null && (requestedAudio != null || tracks.size > 1)
    val primary = playableVideos(preferVideoOnly = needCustomAudio).atQuality(quality, isMetered)
    if (primary != null) {
        if (primary.isVideoOnly && audio != null) {
            addIfNew(primary.url, StreamAttempt.Merged(primary, audio))
        } else if (!primary.isVideoOnly) {
            addIfNew(primary.url, StreamAttempt.Progressive(primary))
        }
    }

    // Fallback 1: HLS manifest with original/selected audio language pinned
    hlsUrl?.takeIf { it.isNotBlank() }?.let { hls ->
        addIfNew(hls, StreamAttempt.Hls(hls, preferredLang))
    }

    // Fallback 2: Best muxed stream (self-contained audio + video, avoids MergingMediaSource issues)
    val bestMuxed = videoOptions
        .filter { !it.isVideoOnly }
        .sortedByDescending { it.height }
        .atQuality(quality, isMetered)
        ?: videoOptions.filter { !it.isVideoOnly }.maxByOrNull { it.height }
    if (bestMuxed != null) {
        addIfNew(bestMuxed.url, StreamAttempt.Progressive(bestMuxed))
    }

    return attempts
}

private fun sameLogicalTrack(a: AudioOption, b: AudioOption): Boolean {
    if (!a.trackId.isNullOrBlank() && !b.trackId.isNullOrBlank()) return a.trackId == b.trackId
    return a.isOriginal == b.isOriginal &&
        a.isDescriptive == b.isDescriptive &&
        a.languageCode == b.languageCode
}

/**
 * Selects the best offline download source:
 * - Audio-only: best original-track MP4/M4A or WebM audio stream.
 * - Video: prefers muxed stream if it already meets the requested quality; otherwise pairs
 *   separate HD video-only + matching-container original audio for local MediaMuxer muxing
 *   (preferring H.264/MP4 + AAC/M4A for universal MediaMuxer compatibility), with a muxed fallback.
 */
fun StreamDetails.downloadSource(audioOnly: Boolean, quality: String): DownloadSource? {
    val tracks = audioOptions.audioTracks()
    val originalTrack = tracks.firstOrNull()
    val preferredAudios = if (originalTrack != null) {
        audioOptions.filter { sameLogicalTrack(it, originalTrack) }
            .ifEmpty { listOf(originalTrack) }
            .sortedByDescending { it.bitrateKbps }
    } else {
        emptyList()
    }

    if (audioOnly) {
        val audio = preferredAudios.firstOrNull { it.mimeType in setOf("audio/mp4", "audio/webm", "audio/x-m4a") }
            ?: audioOptions.firstOrNull { it.mimeType in setOf("audio/mp4", "audio/webm", "audio/x-m4a") }
            ?: return null
        val label = if (audio.bitrateKbps > 0) "Audio · ${audio.bitrateKbps} kbps" else "Audio"
        return DownloadSource(audio.url, if (audio.mimeType == "audio/webm") "webm" else "m4a", label)
    }

    val limit = quality.substringBefore('p').toIntOrNull() ?: 1080
    val muxedOption = videoOptions
        .filter { !it.isVideoOnly && it.mimeType in setOf("video/mp4", "video/webm") }
        .sortedByDescending { it.height }
        .atQuality(quality)
    val muxedFallback = muxedOption?.let {
        DownloadSource(it.url, if (it.mimeType == "video/webm") "webm" else "mp4", it.label)
    }

    // If a self-contained muxed stream already satisfies the requested quality, no muxing needed.
    if (muxedOption != null && muxedOption.height >= limit) {
        return muxedFallback
    }

    // Prefer MP4 (H.264/HEVC, avoiding AV1) + AAC audio for universal MediaMuxer MUXER_OUTPUT_MPEG_4 support.
    val mp4Audio = preferredAudios.firstOrNull { it.mimeType in setOf("audio/mp4", "audio/x-m4a") }
    val mp4Video = if (mp4Audio != null) {
        selectMuxableVideo(videoOptions, "video/mp4", limit)
    } else null

    val webmAudio = preferredAudios.firstOrNull { it.mimeType == "audio/webm" }
    val webmVideo = if (webmAudio != null) {
        selectMuxableVideo(videoOptions, "video/webm", limit)
    } else null

    val bestSeparate: DownloadSource? = when {
        mp4Video != null && mp4Audio != null && (webmVideo == null || mp4Video.height >= webmVideo.height) ->
            DownloadSource(
                url = mp4Video.url,
                extension = "mp4",
                label = mp4Video.label,
                audioUrl = mp4Audio.url,
                fallback = muxedFallback,
            )
        webmVideo != null && webmAudio != null ->
            DownloadSource(
                url = webmVideo.url,
                extension = "webm",
                label = webmVideo.label,
                audioUrl = webmAudio.url,
                fallback = muxedFallback,
            )
        else -> null
    }

    // Only use separate muxing if it actually upgrades resolution over an available muxed stream (or no muxed exists)
    return if (bestSeparate != null && (muxedOption == null || bestSeparateHeight(mp4Video, webmVideo) > muxedOption.height)) {
        bestSeparate
    } else {
        muxedFallback
    }
}

private fun selectMuxableVideo(options: List<StreamOption>, mime: String, limit: Int): StreamOption? {
    val candidates = options.filter { it.isVideoOnly && it.mimeType == mime && !isAv1Codec(it.codec) }
    if (candidates.isEmpty()) return null
    val sorted = candidates.sortedWith(
        compareByDescending<StreamOption> { it.height }
            .thenByDescending { it.codec.startsWith("avc1", ignoreCase = true) },
    )
    return sorted.firstOrNull { it.height <= limit } ?: sorted.minByOrNull { it.height }
}

private fun isAv1Codec(codec: String): Boolean =
    codec.startsWith("av01", ignoreCase = true) || codec.contains("av1", ignoreCase = true)

private fun bestSeparateHeight(mp4: StreamOption?, webm: StreamOption?): Int =
    maxOf(mp4?.height ?: 0, webm?.height ?: 0)

fun queueSecondsLeft(queue: List<VideoItem>, currentId: String?, positionMs: Long): Long {
    val index = queue.indexOfFirst { it.id == currentId }
    if (index < 0) return queue.sumOf { it.durationSec }
    return (queue[index].durationSec - positionMs / 1000).coerceAtLeast(0) +
        queue.drop(index + 1).sumOf { it.durationSec }
}
