package dev.lowstream.app.model

import androidx.compose.runtime.Immutable
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

@Immutable
data class PlaybackErrorInfo(
    val title: String,
    val message: String,
    val canRetry: Boolean = true,
)

/**
 * Translates extractor, network, and Media3 failures into calm, honest, actionable copy.
 */
fun classifyPlaybackError(throwable: Throwable?, isOnline: Boolean): PlaybackErrorInfo {
    if (!isOnline) {
        return PlaybackErrorInfo(
            title = "You’re offline",
            message = "Reconnect to stream this video, or open a saved download.",
            canRetry = true,
        )
    }

    val chain = generateSequence(throwable) { it.cause }.take(8).toList()

    if (chain.any { it is AgeRestrictedContentException }) {
        return PlaybackErrorInfo(
            title = "Age-restricted video",
            message = "YouTube requires sign-in for this video. lowstream doesn’t use accounts.",
            canRetry = false,
        )
    }

    if (chain.any { it is GeographicRestrictionException }) {
        return PlaybackErrorInfo(
            title = "Unavailable in this region",
            message = "The uploader restricted this video in your location.",
            canRetry = false,
        )
    }

    if (chain.any { it is PrivateContentException || it is AccountTerminatedException }) {
        return PlaybackErrorInfo(
            title = "Video unavailable",
            message = "This video is private or the channel is no longer available.",
            canRetry = false,
        )
    }

    if (chain.any { it is PaidContentException }) {
        return PlaybackErrorInfo(
            title = "Members-only video",
            message = "This video requires a paid membership on YouTube.",
            canRetry = false,
        )
    }

    if (chain.any { it is ReCaptchaException }) {
        return PlaybackErrorInfo(
            title = "Temporarily rate-limited",
            message = "YouTube asked for verification. Wait a moment and retry.",
            canRetry = true,
        )
    }

    if (chain.any { it is ContentNotAvailableException }) {
        return PlaybackErrorInfo(
            title = "Video unavailable",
            message = "This video was removed or can’t be loaded right now.",
            canRetry = true,
        )
    }

    val httpCode = chain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()?.responseCode
    if (httpCode != null) {
        return classifyHttpStatus(httpCode)
    }

    val playbackEx = chain.filterIsInstance<PlaybackException>().firstOrNull()
    if (playbackEx != null) {
        return classifyPlaybackErrorCode(playbackEx.errorCode)
    }

    if (chain.any { it is UnknownHostException || it is SocketTimeoutException || it is IOException }) {
        return PlaybackErrorInfo(
            title = "Connection interrupted",
            message = "Check your connection and try again.",
            canRetry = true,
        )
    }

    return PlaybackErrorInfo(
        title = "Couldn’t open this stream",
        message = "Try again or switch to another quality.",
        canRetry = true,
    )
}

internal fun classifyPlaybackErrorCode(errorCode: Int): PlaybackErrorInfo = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    -> PlaybackErrorInfo(
        title = "Connection interrupted",
        message = "Check your connection and retry.",
        canRetry = true,
    )
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> PlaybackErrorInfo(
        title = "Stream link expired",
        message = "YouTube rejected the stream URL. Retry to reload it.",
        canRetry = true,
    )
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    -> PlaybackErrorInfo(
        title = "Format unsupported",
        message = "This device couldn’t decode the stream. Retry or pick another quality.",
        canRetry = true,
    )
    else -> PlaybackErrorInfo(
        title = "Couldn’t play this stream",
        message = "Playback stopped unexpectedly. Retry to reload the stream.",
        canRetry = true,
    )
}

internal fun classifyHttpStatus(httpCode: Int): PlaybackErrorInfo = when (httpCode) {
    403, 410 -> PlaybackErrorInfo(
        title = "Stream link expired",
        message = "YouTube returned HTTP $httpCode. Retry to fetch a fresh stream.",
        canRetry = true,
    )
    429 -> PlaybackErrorInfo(
        title = "Temporarily rate-limited",
        message = "Too many requests right now. Wait a moment and retry.",
        canRetry = true,
    )
    else -> PlaybackErrorInfo(
        title = "Stream server error",
        message = "The server returned HTTP $httpCode. Try again shortly.",
        canRetry = true,
    )
}
