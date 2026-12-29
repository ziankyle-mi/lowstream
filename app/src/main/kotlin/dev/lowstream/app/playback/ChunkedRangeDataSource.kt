package dev.lowstream.app.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

/** Pure-Kotlin upstream slice abstraction so chunking logic is 100% JVM unit-testable. */
internal interface RangeUpstream {
    @Throws(IOException::class)
    fun openRange(position: Long, length: Long): Long

    @Throws(IOException::class)
    fun read(buffer: ByteArray, offset: Int, length: Int): Int

    fun responseHeaders(): Map<String, List<String>>

    @Throws(IOException::class)
    fun close()
}

internal class RangeNotSatisfiableException(cause: Throwable) : IOException("HTTP 416", cause)

/**
 * Pure-Kotlin chunked range state machine: opens a smaller initial chunk (512 KiB) for fast
 * first-frame startup, then 2 MiB chunks to defeat YouTube single-stream bandwidth throttling.
 */
@OptIn(UnstableApi::class)
internal class ChunkedRangeEngine(
    private val upstream: RangeUpstream,
    private val firstChunkBytes: Long = ChunkedRangeDataSource.FIRST_CHUNK_BYTES,
    private val nextChunkBytes: Long = ChunkedRangeDataSource.NEXT_CHUNK_BYTES,
) {
    private var currentPosition: Long = 0L
    private var requestedEnd: Long = Long.MAX_VALUE
    private var knownTotalEnd: Long = Long.MAX_VALUE
    private var currentChunkRequested: Long = 0L
    private var bytesReadInChunk: Long = 0L

    @Throws(IOException::class)
    fun open(position: Long, length: Long): Long {
        currentPosition = position.coerceAtLeast(0L)
        requestedEnd = if (length == C.LENGTH_UNSET.toLong()) {
            Long.MAX_VALUE
        } else {
            currentPosition + length
        }
        knownTotalEnd = requestedEnd

        val openedLen = openChunk(firstChunkBytes)
        val contentTotal = ChunkedRangeDataSource.parseTotalLength(upstream.responseHeaders())
        if (contentTotal != null && contentTotal > 0L) {
            knownTotalEnd = minOf(requestedEnd, contentTotal)
        } else if (openedLen != C.LENGTH_UNSET.toLong() && openedLen < currentChunkRequested) {
            knownTotalEnd = minOf(requestedEnd, currentPosition + openedLen)
        }

        return when {
            knownTotalEnd < Long.MAX_VALUE -> (knownTotalEnd - currentPosition).coerceAtLeast(0L)
            length != C.LENGTH_UNSET.toLong() -> length
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    @Throws(IOException::class)
    fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            val n = upstream.read(buffer, offset, length)
            if (n > 0) {
                currentPosition += n
                bytesReadInChunk += n
                return n
            }
            if (n != C.RESULT_END_OF_INPUT) return n

            if (currentPosition >= knownTotalEnd) return C.RESULT_END_OF_INPUT
            if (knownTotalEnd == Long.MAX_VALUE && bytesReadInChunk < currentChunkRequested) {
                return C.RESULT_END_OF_INPUT
            }

            runCatching { upstream.close() }
            try {
                val nextLen = openChunk(nextChunkBytes)
                if (nextLen == 0L) return C.RESULT_END_OF_INPUT
                val contentTotal = ChunkedRangeDataSource.parseTotalLength(upstream.responseHeaders())
                if (contentTotal != null && contentTotal > 0L) {
                    knownTotalEnd = minOf(requestedEnd, contentTotal)
                }
            } catch (_: RangeNotSatisfiableException) {
                knownTotalEnd = currentPosition
                return C.RESULT_END_OF_INPUT
            }
        }
    }

    fun reset() {
        currentPosition = 0L
        requestedEnd = Long.MAX_VALUE
        knownTotalEnd = Long.MAX_VALUE
        currentChunkRequested = 0L
        bytesReadInChunk = 0L
    }

    @Throws(IOException::class)
    private fun openChunk(chunkBudget: Long): Long {
        val remaining = if (knownTotalEnd < Long.MAX_VALUE) {
            (knownTotalEnd - currentPosition).coerceAtLeast(0L)
        } else {
            chunkBudget
        }
        val reqLen = minOf(chunkBudget, remaining)
        if (reqLen <= 0L) return 0L
        currentChunkRequested = reqLen
        bytesReadInChunk = 0L
        return upstream.openRange(currentPosition, reqLen)
    }
}

/**
 * Splits unbounded or large `googlevideo.com` progressive/adaptive requests into bounded HTTP Range
 * chunks (512 KiB first chunk for fast first-frame startup, then 2 MiB chunks) to avoid YouTube's
 * single-request bandwidth throttling on MergingMediaSource streams.
 *
 * Non-googlevideo URLs, HLS manifests/segments, and small bounded requests pass straight through.
 */
@OptIn(UnstableApi::class)
class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val firstChunkBytes: Long = FIRST_CHUNK_BYTES,
    private val nextChunkBytes: Long = NEXT_CHUNK_BYTES,
) : DataSource {

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val firstChunkBytes: Long = FIRST_CHUNK_BYTES,
        private val nextChunkBytes: Long = NEXT_CHUNK_BYTES,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedRangeDataSource(upstreamFactory.createDataSource(), firstChunkBytes, nextChunkBytes)
    }

    private var activeSpec: DataSpec? = null
    private var engine: ChunkedRangeEngine? = null
    private var isOpen: Boolean = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        activeSpec = dataSpec
        val chunking = shouldChunkHostPath(
            host = dataSpec.uri.host,
            path = dataSpec.uri.path,
            length = dataSpec.length,
            chunkThresholdBytes = nextChunkBytes,
        )
        if (!chunking) {
            engine = null
            val len = upstream.open(dataSpec)
            isOpen = true
            return len
        }

        val adapter = object : RangeUpstream {
            override fun openRange(position: Long, length: Long): Long {
                val chunkSpec = dataSpec.buildUpon()
                    .setPosition(position)
                    .setLength(length)
                    .build()
                return try {
                    upstream.open(chunkSpec)
                } catch (e: HttpDataSource.InvalidResponseCodeException) {
                    if (e.responseCode == 416) throw RangeNotSatisfiableException(e)
                    throw e
                }
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                upstream.read(buffer, offset, length)

            override fun responseHeaders(): Map<String, List<String>> = upstream.responseHeaders

            override fun close() = upstream.close()
        }

        val chunkEngine = ChunkedRangeEngine(adapter, firstChunkBytes, nextChunkBytes)
        engine = chunkEngine
        val len = chunkEngine.open(dataSpec.position, dataSpec.length)
        isOpen = true
        return len
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val activeEngine = engine ?: return upstream.read(buffer, offset, length)
        return activeEngine.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri ?: activeSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    @Throws(IOException::class)
    override fun close() {
        activeSpec = null
        engine?.reset()
        engine = null
        if (isOpen) {
            isOpen = false
            upstream.close()
        }
    }

    companion object {
        const val FIRST_CHUNK_BYTES: Long = 512L * 1024L
        const val NEXT_CHUNK_BYTES: Long = 2L * 1024L * 1024L

        internal fun shouldChunkHostPath(
            host: String?,
            path: String?,
            length: Long,
            chunkThresholdBytes: Long = NEXT_CHUNK_BYTES,
        ): Boolean {
            val lowHost = host?.lowercase() ?: return false
            if (!lowHost.endsWith("googlevideo.com")) return false
            val lowPath = path.orEmpty().lowercase()
            if (lowPath.contains(".m3u8") || lowPath.contains(".mpd")) return false
            return length == C.LENGTH_UNSET.toLong() || length > chunkThresholdBytes
        }

        internal fun parseTotalLength(headers: Map<String, List<String>>): Long? {
            val value = headers.entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
                ?: return null
            val slashIdx = value.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx + 1 >= value.length) return null
            return value.substring(slashIdx + 1).trim().toLongOrNull()
        }
    }
}
